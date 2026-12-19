// Capture only the two transports needed for anonymous probes and already-authorized sockets.
// network.mjs replaces both globals with the workspace guard after module initialization.
export const rawFetch = globalThis.fetch.bind(globalThis);
export const RawSocket = globalThis.WebSocket;

export function watchPath(routes) {
  const changed = () => routes.online();
  globalThis.addEventListener('online', changed);
  globalThis.navigator?.connection?.addEventListener('change', changed);
}
