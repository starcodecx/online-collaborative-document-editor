const EditorEvents = {
  editorTextChanged: 'editor-text-changed',
  userTextChanged: 'user-text-changed',
  upstreamTextChanged: 'upstream-text-changed',
  documentLoaded: 'document-loaded',
  documentDeleted: 'document-deleted',
  beforeSync: 'before-sync',
  beforeSubmitToUpstream: 'before-submit-to-upstream',
  synchronizationError: 'synchronization-error',
  localSubmitAck: 'local-submit-ack',
  socketOpen: 'socket-open',
  socketClose: 'socket-close',
  socketError: 'socket-error'
}

export default EditorEvents
