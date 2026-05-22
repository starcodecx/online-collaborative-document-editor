import ShareDB from 'sharedb/lib/client'
import * as richTextModule from 'rich-text'
import EditorEvents from './EditorEvents'

const LOCAL_SOURCE = 'user'
const richTextType = richTextModule.type || richTextModule.default?.type

if (richTextType) {
  try {
    ShareDB.types.register(richTextType)
  } catch (err) {
    if (!String(err?.message || '').toLowerCase().includes('already')) throw err
  }
}

function hasOps(delta) {
  return Boolean(delta && delta.ops && delta.ops.length > 0)
}

class Synchronizer {
  constructor(editor, composition) {
    this.editor = editor
    this.doc = null
    this.composition = composition
    this.socket = null
    this.connection = null
    this.pendingSubmitCount = 0
  }

  submitDeltaToUpstream(delta) {
    if (!this.doc?.type || !hasOps(delta)) return

    this.pendingSubmitCount += 1
    this.doc.submitOp(delta, { source: LOCAL_SOURCE }, (err) => {
      this.pendingSubmitCount = Math.max(0, this.pendingSubmitCount - 1)
      if (err) {
        this.editor.dispatchEvent(EditorEvents.synchronizationError, err)
        return
      }
      this.doc?.whenNothingPending?.(() => {
        this.editor.dispatchEvent(EditorEvents.localSubmitAck, this.doc)
      })
    })
  }

  syncThroughWebsocket(endpoint, collection, docId) {
    this.close()

    this.socket = new WebSocket(endpoint)
    this.connection = new ShareDB.Connection(this.socket)

    this.socket.addEventListener('open', (event) => {
      this.editor.dispatchEvent(EditorEvents.socketOpen, event)
    })
    this.socket.addEventListener('close', (event) => {
      this.editor.dispatchEvent(EditorEvents.socketClose, event)
    })
    this.socket.addEventListener('error', (event) => {
      this.editor.dispatchEvent(EditorEvents.socketError, event)
    })
    this.connection.on('error', (err) => {
      this.editor.dispatchEvent(EditorEvents.synchronizationError, err)
    })

    this.syncShareDBDocument(this.connection.get(collection, docId))
    return { socket: this.socket, doc: this.doc, connection: this.connection }
  }

  syncShareDBDocument(shareDBDocument) {
    this.doc = shareDBDocument

    shareDBDocument.subscribe((err) => {
      if (err) {
        this.editor.dispatchEvent(EditorEvents.synchronizationError, err)
        return
      }

      if (this.doc.type === null) {
        this.editor.dispatchEvent(EditorEvents.synchronizationError, new Error('协同文档不存在或初始化失败'))
        return
      }

      this.editor.dispatchEvent(EditorEvents.beforeSync, shareDBDocument)
      this.composition.setEditorContent(this.doc.data)

      shareDBDocument.on('op', (delta, source) => {
        // The local Quill instance has already rendered user input.  Applying the
        // same local op again is the direct cause of 123 -> 231 / caret jumping.
        if (source) {
          this.editor.dispatchEvent(EditorEvents.localSubmitAck, this.doc)
          return
        }

        if (!hasOps(delta)) return
        this.composition.submitToEditor(delta)
      })

      shareDBDocument.on('del', () => {
        this.close()
        this.editor.dispatchEvent(EditorEvents.documentDeleted, shareDBDocument)
      })

      shareDBDocument.on('error', (docErr) => {
        this.editor.dispatchEvent(EditorEvents.synchronizationError, docErr)
      })

      this.editor.dispatchEvent(EditorEvents.documentLoaded, shareDBDocument)
    })
  }

  hasPendingSubmit() {
    return this.pendingSubmitCount > 0 || Boolean(this.doc?.hasPending?.())
  }

  close() {
    if (this.doc) {
      this.doc.destroy()
      this.doc = null
    }
    if (this.connection) {
      this.connection.close()
      this.connection = null
    }
    if (this.socket) {
      this.socket.close()
      this.socket = null
    }
    this.pendingSubmitCount = 0
  }
}

export default Synchronizer
