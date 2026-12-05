const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'civic-visitor-414923';
const ADMIN_EMAIL = 'hatsunemikufanhah@gmail.com';

let testEnv;

function validFeedback(uid, overrides = {}) {
  return {
    userId: uid,
    submissionMode: 'google',
    submitterLabel: 'Alex Student',
    ipAddress: '203.0.113.42',
    category: 'feature',
    rating: 5,
    message: 'Love the dark mode and live lesson bell alerts!',
    appVersion: '1.0.0',
    screen: 'STUDENT',
    createdAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

function validGuestFeedback(overrides = {}) {
  return {
    userId: 'guest',
    submissionMode: 'guest',
    submitterLabel: 'Guest',
    ipAddress: '198.51.100.7',
    category: 'feature',
    rating: 5,
    message: 'Testing without a Google account.',
    appVersion: '1.0.0',
    screen: 'STUDENT',
    createdAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

describe('Firestore Security Rules — Canvas Launch Pad Feedback (Google + Write-Only Guest + Admin)', () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: '127.0.0.1',
        port: 8085,
        rules: fs.readFileSync('firestore.rules', 'utf8'),
      },
    });
  });

  after(async () => {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it('allows write-only guest feedback creation with IP, but denies guest reads, lists, updates, deletes, or spoofing Google users', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertSucceeds(anonDb.collection('feedback').doc('fb_guest_1').set(validGuestFeedback()));

    // Guest cannot read, list, update, or delete even the doc they just wrote
    await assertFails(anonDb.collection('feedback').doc('fb_guest_1').get());
    await assertFails(anonDb.collection('feedback').where('userId', '==', 'guest').get());
    await assertFails(anonDb.collection('feedback').doc('fb_guest_1').update({ message: 'Tampered text' }));
    await assertFails(anonDb.collection('feedback').doc('fb_guest_1').delete());

    // Guest cannot impersonate a Google user or inject shadow fields
    await assertFails(anonDb.collection('feedback').doc('fb_spoof_google').set(validFeedback('userA')));
    await assertFails(
      anonDb.collection('feedback').doc('fb_guest_shadow').set(validGuestFeedback({ role: 'admin' }))
    );
    await assertFails(
      anonDb.collection('feedback').doc('fb_guest_short').set(validGuestFeedback({ message: 'Hi' }))
    );
  });

  it('allows authenticated Google user to create, read, list (filtered), and delete own feedback with IP', async () => {
    const dbA = testEnv.authenticatedContext('userA').firestore();
    await assertSucceeds(dbA.collection('feedback').doc('fb_1').set(validFeedback('userA')));
    await assertSucceeds(dbA.collection('feedback').doc('fb_1').get());
    await assertSucceeds(dbA.collection('feedback').where('userId', '==', 'userA').get());
    await assertSucceeds(dbA.collection('feedback').doc('fb_1').delete());
  });

  it('denies mismatched userId/submissionMode, missing/oversized ipAddress, shadow fields, and @DocumentId id', async () => {
    const dbA = testEnv.authenticatedContext('userA').firestore();
    await assertFails(
      dbA.collection('feedback').doc('fb_mismatch').set(validFeedback('userA', { submissionMode: 'guest' }))
    );
    await assertFails(
      dbA.collection('feedback').doc('fb_spoof_user').set(validFeedback('userB'))
    );
    await assertFails(
      dbA.collection('feedback').doc('fb_empty_ip').set(validFeedback('userA', { ipAddress: '' }))
    );
    await assertFails(
      dbA.collection('feedback').doc('fb_long_ip').set(validFeedback('userA', { ipAddress: '1'.repeat(46) }))
    );
    await assertFails(
      dbA.collection('feedback').doc('fb_shadow').set(validFeedback('userA', { role: 'admin' }))
    );
    await assertFails(
      dbA.collection('feedback').doc('fb_idfield').set(validFeedback('userA', { id: 'fb_idfield' }))
    );
  });

  it('denies invalid rating, invalid category, short/oversized message, and future timestamps', async () => {
    const dbA = testEnv.authenticatedContext('userA').firestore();
    await assertFails(dbA.collection('feedback').doc('fb_r6').set(validFeedback('userA', { rating: 6 })));
    await assertFails(dbA.collection('feedback').doc('fb_r0').set(validFeedback('userA', { rating: 0 })));
    await assertFails(dbA.collection('feedback').doc('fb_cat').set(validFeedback('userA', { category: 'other' })));
    await assertFails(dbA.collection('feedback').doc('fb_short').set(validFeedback('userA', { message: 'Hi' })));
    await assertFails(dbA.collection('feedback').doc('fb_long').set(validFeedback('userA', { message: 'x'.repeat(1001) })));
    await assertFails(
      dbA.collection('feedback').doc('fb_future').set(
        validFeedback('userA', { createdAt: new Date(Date.now() + 300_000) })
      )
    );
  });

  it('isolates guest feedback and other users IPs from regular Google users', async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().collection('feedback').doc('fb_a').set(validFeedback('userA'));
      await ctx.firestore().collection('feedback').doc('fb_guest').set(validGuestFeedback());
    });
    const dbB = testEnv.authenticatedContext('userB').firestore();
    await assertFails(dbB.collection('feedback').doc('fb_a').get());
    await assertFails(dbB.collection('feedback').doc('fb_guest').get());
    await assertFails(dbB.collection('feedback').get());
    await assertFails(dbB.collection('feedback').where('userId', '==', 'guest').get());
    await assertFails(dbB.collection('feedback').doc('fb_guest').delete());
  });

  it('allows verified admin to view all Google and guest feedback (with IPs) and delete; denies unverified spoof', async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().collection('feedback').doc('fb_a').set(validFeedback('userA'));
      await ctx.firestore().collection('feedback').doc('fb_guest').set(validGuestFeedback());
    });

    const spoofAdminDb = testEnv.authenticatedContext('spoofUid', {
      email: ADMIN_EMAIL,
      email_verified: false,
    }).firestore();
    await assertFails(spoofAdminDb.collection('feedback').doc('fb_guest').get());
    await assertFails(spoofAdminDb.collection('feedback').get());

    const verifiedAdminDb = testEnv.authenticatedContext('adminUid', {
      email: ADMIN_EMAIL,
      email_verified: true,
    }).firestore();
    await assertSucceeds(verifiedAdminDb.collection('feedback').doc('fb_a').get());
    await assertSucceeds(verifiedAdminDb.collection('feedback').doc('fb_guest').get());
    await assertSucceeds(verifiedAdminDb.collection('feedback').get());
    await assertSucceeds(verifiedAdminDb.collection('feedback').doc('fb_guest').delete());
  });
});
