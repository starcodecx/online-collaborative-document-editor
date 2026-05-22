import Quill from 'quill'
import EditorEvents from './EditorEvents'

const Delta = Quill.import('delta')

function deltaHasOps(delta) {
  return Boolean(delta && delta.ops && delta.ops.length > 0)
}

function deltaInsertLength(insert) {
  return typeof insert === 'string' ? insert.length : 1
}

/**
 * This class is intentionally kept very close to the Composition implementation
 * from miks-collaborative-editor.  Its job is to protect Quill's IME
 * composition lifecycle: remote ShareDB ops are paused while a Chinese input
 * method is composing text, then merged with the final local characters after
 * compositionend.  Do not submit Quill's temporary pinyin DOM mutations directly
 * to ShareDB outside this class.
 */
class Composition {
  constructor(editor) {
    this.editor = editor
    this.quill = editor.quill
    this.synchronizer = null
    this.compositionInProgress = false

    this.upstreamPendingDeltas = []
    this.pendingSubmitDeltas = []
    this.disposers = []

    this.clear()
    this.latestCompositionEndTicket = null
    this.compositionStatus = false

    this.bindEvents()
  }

  bindEvents() {
    const root = this.quill.root

    const onCompositionStart = () => {
      this.compositionStatus = true
      this.compositionInProgress = true
    }

    const onCompositionEnd = (event) => {
      this.compositionStatus = false
      const ticket = event.timeStamp
      this.latestCompositionEndTicket = ticket

      window.setTimeout(() => {
        // When a user chooses a Chinese candidate with number keys, the browser
        // may fire another compositionstart immediately after compositionend.
        // Only the last compositionend is allowed to flush local text to ShareDB.
        if (this.compositionStatus || ticket !== this.latestCompositionEndTicket) return
        this.compositionInProgress = false
        this.flush()
      }, 400)
    }

    const onTextChange = (delta, oldDelta, source) => {
      // Text changes must only be processed by Composition and then sent through
      // our own event system.  Applying remote or local fixing deltas must not be
      // submitted back to ShareDB.
      if (source !== Quill.sources.USER) return

      const convertedDelta = this.localOnlyDelta.revert.transform(delta, true)
      const convertedOldDelta = oldDelta.compose(this.localOnlyDelta.revert)

      this.transformLocalOnlyDelta(delta)
      this.submitToUpstream(convertedDelta, convertedOldDelta)
    }

    root.addEventListener('compositionstart', onCompositionStart)
    root.addEventListener('compositionend', onCompositionEnd)
    this.quill.on('text-change', onTextChange)

    this.disposers.push(() => root.removeEventListener('compositionstart', onCompositionStart))
    this.disposers.push(() => root.removeEventListener('compositionend', onCompositionEnd))
    this.disposers.push(() => this.quill.off('text-change', onTextChange))
  }

  destroy() {
    this.disposers.forEach((dispose) => dispose())
    this.disposers = []
    this.upstreamPendingDeltas.length = 0
    this.pendingSubmitDeltas.length = 0
    this.synchronizer = null
  }

  clear() {
    this.localOnlyDelta = {
      change: new Delta(),
      revert: new Delta(),
      steps: [],
      originalSteps: []
    }
  }

  getEditorContents() {
    const delta = this.quill.getContents()
    return delta.compose(this.localOnlyDelta.revert)
  }

  setSynchronizer(synchronizer) {
    this.synchronizer = synchronizer
  }

  flush(oldDelta) {
    const upstreamDelta = this.composeDeltas(this.upstreamPendingDeltas)
    const [localChangeDelta, finalSubmittedDelta] = this.handleSubmitDeltaMerge(upstreamDelta)
    const changeDelta = upstreamDelta.compose(finalSubmittedDelta)

    oldDelta = this.handleLocalDeltaMerge(upstreamDelta, localChangeDelta, finalSubmittedDelta, oldDelta)

    this.upstreamPendingDeltas.length = 0
    this.pendingSubmitDeltas.length = 0

    if (deltaHasOps(upstreamDelta)) {
      this.editor.dispatchEvent(EditorEvents.upstreamTextChanged, { delta: upstreamDelta, oldDelta })
    }

    if (deltaHasOps(finalSubmittedDelta)) {
      this.editor.dispatchEvent(EditorEvents.userTextChanged, {
        delta: finalSubmittedDelta,
        oldDelta: oldDelta.compose(upstreamDelta)
      })
    }

    if (deltaHasOps(changeDelta)) {
      this.editor.dispatchEvent(EditorEvents.editorTextChanged, { delta: changeDelta, oldDelta })
    }
  }

  submitToUpstream(delta, oldDelta) {
    if (!deltaHasOps(delta)) return
    this.addPendingSubmitDelta(delta)

    if (!this.isComposing()) {
      this.flush(oldDelta)
    }
  }

  setEditorContent(delta, source = Quill.sources.SILENT) {
    this.clear()
    this.editor.quill.setContents(delta, source)
    this.editor.dispatchEvent(EditorEvents.editorTextChanged, {
      delta,
      oldDelta: new Delta().insert('\n')
    })
  }

  submitToEditor(delta) {
    if (!deltaHasOps(delta)) return
    this.addUpstreamPendingDelta(delta)

    if (!this.isComposing()) {
      this.flush()
    }
  }

  submitLocalFixingDelta(delta) {
    this.updateQuill(delta, Quill.sources.SILENT)
  }

  isComposing() {
    return this.compositionInProgress
  }

  handleLocalDeltaMerge(upstreamDelta, localChangeDelta, finalSubmittedDelta, oldDelta) {
    let revertDelta = new Delta()

    if (!oldDelta || deltaHasOps(upstreamDelta)) {
      // localChangeDelta is expected to contain retain/insert operations here;
      // reverting inserted text makes room for upstream ops, then we redo the
      // transformed local input at the correct OT position.
      localChangeDelta.ops.forEach((op) => {
        if (op.retain) {
          revertDelta.retain(op.retain)
        } else if (op.insert) {
          revertDelta.delete(deltaInsertLength(op.insert))
        }
      })
    }

    if (!oldDelta) {
      const currentDoc = this.getEditorContents()
      oldDelta = currentDoc.compose(revertDelta)
    }

    if (deltaHasOps(upstreamDelta)) {
      const localFixingDelta = revertDelta.compose(upstreamDelta).compose(finalSubmittedDelta)
      this.updateQuill(localFixingDelta, Quill.sources.SILENT)
    }

    return oldDelta
  }

  handleSubmitDeltaMerge(upstreamDelta) {
    const pendingSubmitDelta = this.composeDeltas(this.pendingSubmitDeltas)
    const transformedPendingSubmitDelta = upstreamDelta.transform(pendingSubmitDelta, true)

    this.editor.dispatchEvent(EditorEvents.beforeSubmitToUpstream, transformedPendingSubmitDelta)
    this.synchronizer?.submitDeltaToUpstream(transformedPendingSubmitDelta)

    return [pendingSubmitDelta, transformedPendingSubmitDelta]
  }

  addUpstreamPendingDelta(delta) {
    this.upstreamPendingDeltas.push(delta)
  }

  addPendingSubmitDelta(delta) {
    this.pendingSubmitDeltas.push(delta)
  }

  addLocalOnlyDelta(changeDelta, revertDelta, convertAgainstLocalOnlyDelta = true) {
    const convertedChange = convertAgainstLocalOnlyDelta
      ? this.localOnlyDelta.change.transform(changeDelta, true)
      : changeDelta
    const convertedRevert = convertAgainstLocalOnlyDelta
      ? this.localOnlyDelta.change.transform(revertDelta, true)
      : revertDelta

    this.quill.updateContents(convertedChange, Quill.sources.SILENT)

    const id = Math.ceil(Math.random() * 100000)
    this.localOnlyDelta.steps.push({ id, change: convertedChange, revert: convertedRevert })
    this.localOnlyDelta.originalSteps.push({ change: changeDelta, revert: revertDelta })

    this.updateLocalOnlyDelta()
    return id
  }

  removeLocalOnlyDelta(id) {
    const idx = this.localOnlyDelta.steps.findIndex((element) => element.id === id)

    if (idx === -1) return null

    let step = this.localOnlyDelta.steps.splice(idx, 1)
    step = step[0]

    this.quill.updateContents(step.revert, Quill.sources.SILENT)
    this.transformLocalOnlyDelta(step.revert)

    const originalStep = this.localOnlyDelta.originalSteps.splice(idx, 1)
    this.updateLocalOnlyDelta()

    return originalStep[0]
  }

  transformLocalOnlyDelta(delta) {
    this.localOnlyDelta.steps.forEach((step) => {
      step.change = delta.transform(step.change, true)
      step.revert = delta.transform(step.revert, true)
    })

    this.updateLocalOnlyDelta()
  }

  updateLocalOnlyDelta() {
    this.localOnlyDelta.change = new Delta()
    this.localOnlyDelta.revert = new Delta()

    for (let i = 0, l = this.localOnlyDelta.steps.length; i < l; i += 1) {
      this.localOnlyDelta.change = this.localOnlyDelta.change.compose(this.localOnlyDelta.steps[i].change)
    }

    for (let i = this.localOnlyDelta.steps.length - 1; i >= 0; i -= 1) {
      this.localOnlyDelta.revert = this.localOnlyDelta.revert.compose(this.localOnlyDelta.steps[i].revert)
    }
  }

  updateQuill(delta, source) {
    const convertedDelta = this.localOnlyDelta.change.transform(delta, true)
    this.quill.updateContents(convertedDelta, source)

    if (source !== Quill.sources.USER) {
      this.transformLocalOnlyDelta(convertedDelta)
    }
  }

  composeDeltas(deltaArray) {
    let merged = new Delta()

    deltaArray.forEach((delta) => {
      merged = merged.compose(delta)
    })

    return merged
  }
}

export default Composition
