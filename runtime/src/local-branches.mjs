// `local-project/list-branches` reply → the new-chat picker's page.
//
// The daemon answers `{success, result}` on the machine RPC; a refusal is `{success:false}`.
// Branch selectors stay opaque (`lody:branch:local:<name>` / `lody:branch:remote:<remote>:<name>`);
// native renders their labels and sends the selector back as the session's worktree base branch.
const LIMIT = 1000;
const MAX_SELECTOR = 4096;

function selectors(value) {
  if (!Array.isArray(value)) return [];
  return value
    .filter((item) => typeof item === 'string' && item.length > 0 && item.length <= MAX_SELECTOR)
    .slice(0, LIMIT);
}

function text(value) {
  return typeof value === 'string' && value && value.length <= MAX_SELECTOR ? value : null;
}

export function localBranchPage(reply) {
  const body = reply?.result;
  if (reply?.error || !body || typeof body !== 'object' || body.success !== true)
    throw Error('branches_unavailable');
  const value = body.result;
  if (!value || typeof value !== 'object') throw Error('branches_unavailable');
  // A folder that is not a Git repository has no branches; the picker stays hidden.
  if (value.git === false) {
    return {git: false, names: [], pinned: [], current: null, defaultBranch: null, nextCursor: null};
  }
  if (value.git !== true) throw Error('branches_unavailable');
  return {
    git: true,
    names: selectors(value.branches),
    pinned: selectors(value.pinnedBranches),
    current: text(value.currentBranch),
    defaultBranch: text(value.defaultBranch),
    nextCursor: text(value.nextCursor),
  };
}
