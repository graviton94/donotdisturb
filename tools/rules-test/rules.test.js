// What an app may and may not do in Firestore (firestore.rules), against the emulator:
//   cd tools/rules-test && npm install && npm test        (needs Java 21; the emulator is downloaded once)
import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails as no, assertSucceeds as yes, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getCountFromServer, getDoc, getDocs, limit, query, serverTimestamp, setDoc, setLogLevel, Timestamp, updateDoc } from 'firebase/firestore';

setLogLevel('silent');   // a refused write is the point here

const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080').split(':');
let env;
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-dnd', firestore: { host, port: Number(port), rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') } });
});
after(() => env.cleanup());
beforeEach(() => env.clearFirestore());

const as = uid => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const save = (rev, more = {}) => ({ save: '{"level":3}', level: 3, savedAt: serverTimestamp(), app: '0.5.0', phone: 'phone-aaaa', rev, ...more });
const put = (path, data) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), data));
const ago = s => Timestamp.fromMillis(Date.now() - s * 1000);
const users = (db, uid = 'a') => doc(db, 'users', uid);

test('a save belongs to one player', async () => {
  await yes(setDoc(users(as('a')), save(1)));
  await yes(getDoc(users(as('a'))));
  await no(getDoc(users(as('b')))); await no(getDoc(users(as(null)))); await no(getDocs(collection(as('a'), 'users')));
  await no(setDoc(users(as('b')), save(2))); await no(setDoc(users(as(null)), save(2)));
  await no(deleteDoc(users(as('a'))));
});

test('only the phone that saw the last write writes the next one', async () => {
  await put('users/a', save(7, { savedAt: ago(60) }));
  await no(setDoc(users(as('a')), save(7, { phone: 'phone-bbbb' })));
  await no(setDoc(users(as('a')), save(1, { phone: 'phone-bbbb' })));
  await no(setDoc(users(as('a')), save(9)));
  await yes(setDoc(users(as('a')), save(8)));
});

test('a first save starts at 1 and writes are spaced', async () => {
  await no(setDoc(users(as('a')), save(2)));
  await yes(setDoc(users(as('a')), save(1)));
  await no(setDoc(users(as('a')), save(2)));
});

test('a save has only its own fields, in their size and at the server time', async () => {
  const bad = [{ save: 'x'.repeat(900000) }, { save: '' }, { save: 5 }, { level: '3' }, { level: 0 }, { level: 1e9 }, { savedAt: Timestamp.fromMillis(0) }, { app: 'v'.repeat(41) },
    { phone: 'short' }, { rev: '1' }, { admin: true }, { revision: 'f00' }];
  for (const more of bad) await no(setDoc(users(as('a')), save(1, more)));
  const { phone, ...without } = save(1); await no(setDoc(users(as('a')), without));
  await yes(setDoc(users(as('a')), save(1, { save: 'x'.repeat(899999) })));
});

test('boards are read page by page and written by nobody', async () => {
  await put('weekly/2027-W02-C1/scores/p1', { points: 9, rankKey: '000:9' }); await put('weekly/2027-W02-C1/tops/000', { of: 1 }); await put('weekly/2027-W02-C1/champions/000', { id: 'p1' });
  const scores = db => collection(db, 'weekly/2027-W02-C1/scores');
  await no(getDocs(query(scores(as('a')), limit(20)))); await no(getCountFromServer(scores(as('a')))); await no(getDocs(collection(as('a'), 'weekly/2027-W02-C1/tops')));
  await yes(getDoc(doc(as(null), 'weekly/2027-W02-C1/tops/000'))); await yes(getDoc(doc(as(null), 'weekly/2027-W02-C1/scores/p1'))); await yes(getDoc(doc(as(null), 'weekly/2027-W02-C1/champions/000')));
  for (const db of [as(null), as('a')]) {
    await no(setDoc(doc(db, 'weekly/2027-W02-C1/scores/a'), { points: 9 })); await no(updateDoc(doc(db, 'weekly/2027-W02-C1/scores/p1'), { points: 99 }));
    await no(deleteDoc(doc(db, 'weekly/2027-W02-C1/scores/p1'))); await no(setDoc(doc(db, 'weekly/2027-W02-C1/tops/000'), { of: 2 })); await no(setDoc(doc(db, 'weekly/2027-W02-C1/champions/000'), { id: 'a' }));
    await no(setDoc(doc(db, 'weekly/2026-W50-L0/scores/a'), { scoreLog: 5, score: '5', name: '#abcd', at: serverTimestamp() }));
  }
});

test('a settled result is read by its player only', async () => {
  await put('weekly/2027-W02-C1/results/a', { rank: 1 });
  await yes(getDoc(doc(as('a'), 'weekly/2027-W02-C1/results/a'))); await no(getDoc(doc(as('b'), 'weekly/2027-W02-C1/results/a')));
  await no(getDocs(collection(as('a'), 'weekly/2027-W02-C1/results'))); await no(setDoc(doc(as('a'), 'weekly/2027-W02-C1/results/a'), { rank: 1 }));
});

test('server records are closed', async () => {
  for (const path of ['weekly/2027-W02-C1', 'weekly/2027-W02-C1/daily/p1', 'weekly/2027-W02-C1/rejected/p1/runs/r', 'weeklyRankOwners/a/weeks/2027-W02-C1', 'growthLog/a', 'growthReview/a',
    'playReceipts/t', 'social/a', 'friendCodes/ABCD2345', 'feedback/1-a-0', 'ops/stops', 'playHeirs/a', 'anything/else']) {
    await put(path, { owner: 'a' }); await no(getDoc(doc(as('a'), path))); await no(setDoc(doc(as('a'), path), { owner: 'a' })); await no(deleteDoc(doc(as('a'), path)));
  }
});

test('a guest account that only keeps a purchase owns nothing', async () => {
  const guest = env.authenticatedContext('g', { firebase: { sign_in_provider: 'anonymous' } }).firestore();
  await no(setDoc(users(guest, 'g'), save(1))); await no(getDoc(users(guest, 'g')));
});
