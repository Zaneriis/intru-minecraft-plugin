'use strict';
// PR 4 bis : l'objet « prêt » ne peut ni être jeté, ni déplacé (clic, touche numérique) ; repasser « pas prêt »
// pendant le décompte annule le départ.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

module.exports = {
  name: 'Objet « prêt » intouchable, décompte annulé quand quelqu\'un repasse « pas prêt »',
  timeout: 120000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400);
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('BRIEFING', 10000);
    const alice = ctx.players.Alice;
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(4) === 'red_concrete', { label: `objet de ${c.name}` });

    // Jeter l'objet, le déplacer à la souris, l'échanger par touche numérique : rien ne bouge.
    await alice.bot.tossStack(alice.bot.inventory.slots[40]).catch(() => {});
    await sleep(800);
    assert.equal(alice.hotbar(4), 'red_concrete', 'l\'objet ne doit pas pouvoir être jeté');
    await alice.bot.moveSlotItem(40, 9).catch(() => {});
    await sleep(800);
    assert.equal(alice.hotbar(4), 'red_concrete', 'l\'objet ne doit pas pouvoir être déplacé');
    assert.equal(alice.bot.inventory.slots[9], null, 'rien ne doit avoir atterri dans l\'inventaire');
    await alice.bot.clickWindow(9, 4, 2).catch(() => {});
    await sleep(800);
    assert.equal(alice.hotbar(4), 'red_concrete', 'la touche numérique ne doit pas échanger l\'objet');

    // Tout le monde est prêt : le décompte démarre ; Alice change d'avis, le départ est annulé.
    for (const c of ctx.everyone) {
      c.bot.setQuickBarSlot(4);
      c.bot.activateItem();
      await c.waitUntil(() => c.hotbar(4) === 'lime_concrete', { label: `${c.name} prêt` });
    }
    const mark = alice.mark();
    alice.bot.activateItem();
    await alice.waitFor('chat', (e) => e.text.includes('Alice n\'est plus prêt'), { since: mark, label: 'départ annulé' });
    await alice.waitUntil(() => alice.hotbar(4) === 'red_concrete', { label: 'Alice repasse pas prêt' });
    await sleep(4000); // bien plus que les 3 s du décompte
    assert.match(await ctx.status(), /étape BRIEFING/, 'l\'épreuve ne doit pas démarrer');

    // Elle se remet prêt : le décompte repart et l'épreuve démarre.
    alice.bot.activateItem();
    await ctx.waitPhase('RUNNING', 10000);
    await ctx.cmd('stop', 300);
  },
};
