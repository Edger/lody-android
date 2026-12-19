// Mirrors the iOS streams-client 0.17.1 instrumentation. Fail the pilot build on SDK drift.
// No frame contents, stream IDs or credentials are passed to the route selector.
export function observeReceipts(source) {
  const replace = (anchor, code) => {
    const parts = source.split(anchor);
    if (parts.length !== 2) throw Error('Unexpected streams-client receipt hook: ' + anchor);
    source = parts.join(code);
  };
  const after = (anchor, code) => replace(anchor, anchor + '\n' + code);
  after('if (!pending || pending.kind === "auth") return;', 'if (pending.kind === "append" && frame.type === "ack") safeCall(() => pending.lodyReceipt?.("ack"));');
  after('onClose(conn, code, local, immediateReconnect = false) {\n\t\tif (conn !== this.conn) return;',
    'if (local && (code === 4202 || code === 1006)) safeCall(() => conn.socket.lodySyncSample?.(code === 4202 ? "heartbeat_timeout" : "connect_timeout"));');
  // Keep other outstanding writes alive, queue new ones and reuse the SDK
  // reconnect path only once the old connection has settled all responses.
  after('activeConn.pending.delete(activeReqId);',
    'if (pending.kind === "append") safeCall(() => { if (pending.lodyReceipt?.("ack_timeout") === true) activeConn.lodyRetire = true; });');
  after('rejectOnce(this.writeTimeoutError(operation, false));',
    'if (activeConn.lodyRetire && !activeConn.pending.size && activeConn === this.conn) this.dropConnection(activeConn, 1000, true);');
  replace('socket.onmessage = (event) => this.onMessage(conn, event.data);',
    'socket.onmessage = (event) => { this.onMessage(conn, event.data); if (conn.lodyRetire && !conn.pending.size && conn === this.conn) this.dropConnection(conn, 1000, true); };');
  replace('if (this.status === "ready" && this.conn) {\n\t\t\tthis.runWrite(this.conn, write);',
    'if (this.status === "ready" && this.conn && !this.conn.lodyRetire) {\n\t\t\tthis.runWrite(this.conn, write);');
  after('conn.socket.send(bytes);', 'if (frame.type === "append") safeCall(() => { const pending = conn.pending.get(frame.reqId); if (pending) pending.lodyReceipt = conn.socket.lodyWriteObserver?.(); });');
  return source;
}
