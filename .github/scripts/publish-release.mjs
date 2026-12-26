import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { copyFileSync, readFileSync } from 'node:fs';
import { strict as assert } from 'node:assert';

const { GH_REPO, VERSION, GITHUB_SHA, GITHUB_RUN_ID, GITHUB_RUN_NUMBER, GITHUB_RUN_ATTEMPT } = process.env;
assert.match(VERSION, /^\d+\.\d+\.\d+$/);
const repo = `repos/${GH_REPO}`;
const tag = `v${VERSION}`;
const names = ['android-arm64.apk', 'windows-x64-setup.exe', 'macos-arm64.dmg']
  .map(suffix => `Venera-${VERSION}-${suffix}`);
const files = names.map(name => `dist/${name}`);
const digests = files.map(file => 'sha256:' + createHash('sha256').update(readFileSync(file)).digest('hex'));

function gh(...args) {
  execFileSync('gh', args, { stdio: 'inherit' });
}

function api(path, method = 'GET', body) {
  const args = ['api', `${repo}/${path}`, '--method', method];
  if (body) args.push('--input', '-');
  const result = execFileSync('gh', args, { input: JSON.stringify(body), encoding: 'utf8' });
  return result.trim() ? JSON.parse(result) : null;
}

function pages(path) {
  return JSON.parse(execFileSync('gh', ['api', '--paginate', '--slurp', `${repo}/${path}`],
    { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }));
}

function assertCurrent() {
  assert.equal(api('git/ref/heads/release').object.sha, GITHUB_SHA, 'Superseded release run');
}

function checkAssets(release, expected) {
  return expected.map((name, index) => {
    const asset = release.assets.find(item => item.name === name);
    assert.equal(asset?.state, 'uploaded', `Incomplete upload: ${name}`);
    assert.equal(asset.digest, digests[index], `SHA-256 mismatch: ${name}`);
    return asset.id;
  });
}

// Upload under temporary names first. --clobber would remove working downloads before uploading.
function replaceInstallers(release) {
  assert(!release.immutable && !release.draft && !release.prerelease);
  const prefix = `${GITHUB_RUN_ID}-${GITHUB_RUN_ATTEMPT}-`;
  const staging = names.map(name => prefix + name);
  const previous = names.map(name => release.assets.find(asset => asset.name === name));
  const rename = (id, name) => api(`releases/assets/${id}`, 'PATCH', { name });
  const undo = [];
  try {
    staging.forEach((name, i) => copyFileSync(files[i], `dist/${name}`));
    gh('release', 'upload', tag, ...staging.map(name => `dist/${name}`));
    const uploaded = checkAssets(api(`releases/${release.id}`), staging);
    assertCurrent();
    const ref = api(`git/ref/tags/${tag}`).object;
    assert.equal(ref.type, 'commit', 'Expected a lightweight version tag');
    names.forEach((name, i) => {
      const old = previous[i];
      if (old) {
        rename(old.id, 'previous-' + prefix + name);
        undo.push(() => rename(old.id, name));
      }
      rename(uploaded[i], name);
      undo.push(() => rename(uploaded[i], staging[i]));
    });
    checkAssets(api(`releases/${release.id}`), names);
    if (ref.sha !== GITHUB_SHA) {
      api(`git/refs/tags/${tag}`, 'PATCH', { sha: GITHUB_SHA, force: true });
    }
  } catch (error) {
    for (const restore of undo.reverse()) restore();
    for (const asset of api(`releases/${release.id}`).assets) {
      if (staging.includes(asset.name)) api(`releases/assets/${asset.id}`, 'DELETE');
    }
    throw error;
  }
  api(`releases/${release.id}`, 'PATCH', { target_commitish: GITHUB_SHA, make_latest: 'true' });
  for (const old of previous) {
    if (old) api(`releases/assets/${old.id}`, 'DELETE');
  }
}

assertCurrent();
const releases = pages('releases?per_page=100').flat();
const stable = releases.filter(r => !r.draft && !r.prerelease && /^v\d+\.\d+\.\d+$/.test(r.tag_name));
const compare = name => name.localeCompare(tag, 'en', { numeric: true });
assert(!stable.some(r => compare(r.tag_name) > 0), 'Refusing to replace a newer release');
const existing = releases.find(r => r.tag_name === tag);
if (existing) {
  replaceInstallers(existing);
} else {
  gh('release', 'create', tag, ...files, '--target', GITHUB_SHA, '--title', tag, '--notes', '', '--latest');
}

// Clean up only after all three public downloads and the version tag match this build.
assertCurrent();
const latest = api('releases/latest');
assert.equal(latest.tag_name, tag);
assert.equal(api(`git/ref/tags/${tag}`).object.sha, GITHUB_SHA);
checkAssets(latest, names);
console.log(`Published ${latest.html_url}`);
for (const release of stable) {
  if (compare(release.tag_name) >= 0) continue;
  console.log(`Removing release ${release.tag_name}, retaining its Git tag`);
  api(`releases/${release.id}`, 'DELETE');
}

const runs = pages('actions/workflows/release.yml/runs?branch=release&per_page=100')
  .flatMap(page => page.workflow_runs);
for (const run of runs) {
  if (run.head_branch !== 'release' || run.status !== 'completed' ||
      run.run_number >= Number(GITHUB_RUN_NUMBER) || String(run.id) === GITHUB_RUN_ID) continue;
  console.log(`Removing older release run ${run.id}`);
  api(`actions/runs/${run.id}`, 'DELETE');
}
