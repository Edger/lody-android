// Mirrors the iOS streams-client 0.17.1 instrumentation. Fail the pilot build on SDK drift.
// No frame contents, stream IDs or credentials are passed to the route selector.
export function observeReceipts(source) {
  const after = (anchor, code) => {
    const parts = source.split(anchor);
    if (parts.length !== 2) throw Error('Unexpected streams-client receipt hook: ' + anchor);
    source = parts.join(anchor + '\n' + code);
  };
  after('if (!pending || pending.kind === "auth") return;', 'if (pending.kind === "append" && frame.type === "ack") safeCall(() => pending.lodyReceipt?.("ack"));');
  after('onClose(conn, code, local, immediateReconnect = false) {\n\t\tif (conn !== this.conn) return;',
    'if (local && (code === 4202 || code === 1006)) safeCall(() => conn.socket.lodySyncSample?.(code === 4202 ? "heartbeat_timeout" : "connect_timeout"));');
  after('activeConn.pending.delete(activeReqId);','if (pending.kind === "append") safeCall(() => pending.lodyReceipt?.("ack_timeout"));');
  after('conn.socket.send(bytes);', 'if (frame.type === "append") safeCall(() => { const pending = conn.pending.get(frame.reqId); if (pending) pending.lodyReceipt = conn.socket.lodyWriteObserver?.(); });');
  return source;
}
