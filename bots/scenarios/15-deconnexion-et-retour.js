'use strict';
// PR 6 : partir après l'attribution des intrus annule la participation à l'épreuve qui suit, même si on revient :
// le joueur regarde en spectateur, ne bloque pas le « prêt », est classé dernier, puis retrouve son mode de jeu.
const assert = require('node:assert/strict');
const { Client, sleep } = require('../lib/client');

module.exports = {
  name: 'Déconnexion puis retour pendant le « prêt » : spectateur, classé dernier, mode rendu',
  timeout: 150000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400); // rôle puis roue
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    await ctx.cmd('skip', 400); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);

    // Bob part puis revient : message avec son score, il regarde en spectateur et n'a pas d'objet « prêt ».
    const markAdmin = ctx.admin.mark();
    await ctx.players.Bob.quit();
    await ctx.admin.waitFor('chat', (e) => e.text.includes("Bob s'est déconnecté"), { since: markAdmin, label: 'annonce du départ de Bob' });
    const bob = await Client.connect('Bob', ctx.opts);
    ctx.players.Bob = bob;
    ctx.everyone[ctx.everyone.findIndex((c) => c.name === 'Bob')] = bob;
    await bob.waitFor('chat', (e) => e.text.includes('Tu es de retour') && e.text.includes('100 points'), { label: 'message de retour avec le score' });
    await bob.waitUntil(() => bob.gameMode() === 'spectator', { label: 'Bob regarde en spectateur' });
    assert.equal(bob.hotbar(4), null, 'pas d\'objet « prêt » pour Bob');

    // Les autres se mettent prêts : le décompte démarre sans attendre Bob (et sans le délai de 60 s).
    for (const c of [ctx.admin, ctx.players.Alice, ctx.players.Carol]) {
      c.bot.setQuickBarSlot(4);
      c.bot.activateItem();
      await c.waitUntil(() => c.hotbar(4) === 'lime_concrete', { label: `${c.name} prêt` });
    }
    const mark = ctx.admin.mark();
    await ctx.waitPhase('RUNNING', 15000);
    await ctx.waitPhase('VOTE', 15000);
    const ranking = ctx.admin.texts('chat', mark).join(' | ');
    assert.match(ranking, /4\. Bob : \+10 points \(absent\)/, `Bob doit être dernier : ${ranking}`);
    // Fin de l'épreuve : il retrouve son mode de jeu.
    await bob.waitUntil(() => bob.gameMode() === 'survival', { label: 'Bob de retour en survie' });
    await ctx.cmd('skip', 400);
    await ctx.waitNoGame(15000);
    await sleep(300);
  },
};
