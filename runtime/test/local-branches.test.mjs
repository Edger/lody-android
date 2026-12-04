import test from 'node:test';
import assert from 'node:assert/strict';
import {localBranchPage} from '../src/local-branches.mjs';

const reply = (value) => ({result: {success: true, result: value}});

test('a local branch page keeps selectors and paging, dropping malformed rows', () => {
  const page = localBranchPage(reply({
    git: true,
    branches: ['lody:branch:local:main', '', 42, 'lody:branch:remote:origin:feature'],
    pinnedBranches: ['lody:branch:local:main'],
    currentBranch: 'lody:branch:local:main',
    defaultBranch: 'lody:branch:local:main',
    truncated: true,
    nextCursor: 'next-page',
    totalCount: 3,
  }));
  assert.deepEqual(page, {
    git: true,
    names: ['lody:branch:local:main', 'lody:branch:remote:origin:feature'],
    pinned: ['lody:branch:local:main'],
    current: 'lody:branch:local:main',
    defaultBranch: 'lody:branch:local:main',
    nextCursor: 'next-page',
  });
});

test('a non-Git folder answers git=false instead of an empty list', () => {
  assert.deepEqual(localBranchPage(reply({git: false})), {
    git: false, names: [], pinned: [], current: null, defaultBranch: null, nextCursor: null,
  });
});

test('a refused or malformed reply is an error the picker can retry', () => {
  assert.throws(() => localBranchPage({result: {success: false, error: 'access_denied'}}), /branches_unavailable/);
  assert.throws(() => localBranchPage({error: {message: 'timeout'}}), /branches_unavailable/);
  assert.throws(() => localBranchPage({result: {success: true}}), /branches_unavailable/);
  assert.throws(() => localBranchPage(reply({})), /branches_unavailable/);
});
