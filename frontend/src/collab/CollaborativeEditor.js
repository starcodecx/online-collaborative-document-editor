import Quill from 'quill'
import Composition from './Composition'
import Synchronizer from './Synchronizer'

class CollaborativeEditor {
  constructor(container, quillOptions) {
    this.eventHandlers = {}
    this.quill = new Quill(container, quillOptions)
    this.composition = new Composition(this)
    this.synchronizer = new Synchronizer(this, this.composition)
    this.composition.setSynchronizer(this.synchronizer)
  }

  syncThroughWebsocket(endpoint, collection, docId) {
    this.composition.clear()
    return this.synchronizer.syncThroughWebsocket(endpoint, collection, docId)
  }

  getEditorContents() {
    return this.composition.getEditorContents()
  }

  on(event, handler) {
    const handlerId = Math.ceil(Math.random() * 1000000)
    if (!this.eventHandlers[event]) this.eventHandlers[event] = {}
    this.eventHandlers[event][handlerId] = handler
    return handlerId
  }

  off(event, handlerId) {
    if (this.eventHandlers[event]?.[handlerId]) {
      delete this.eventHandlers[event][handlerId]
    }
  }

  dispatchEvent(event, payload) {
    if (!this.eventHandlers[event]) return
    Object.keys(this.eventHandlers[event]).forEach((handlerId) => {
      this.eventHandlers[event][handlerId](payload)
    })
  }

  close() {
    this.eventHandlers = {}
    this.composition.destroy()
    this.synchronizer.close()
  }
}

export default CollaborativeEditor
