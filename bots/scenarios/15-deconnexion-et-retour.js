'use strict';
// PR 6 : un joueur qui se déconnecte pendant l'attente du « prêt » ne bloque pas la partie ; à son retour il
// retrouve son score et son objet « prêt » ; s'il repart et ne revient pas avant la fin de l'épreuve il est classé dernier.
const assert = require('node:assert/strict');
const { Client, sleep } = require('../lib/client');

module.exports = {
  name: 'Déconnexion et retour pendant le « prêt », puis départ : classé dernier',
  timeout: 150000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400); // rôle puis roue
    await ctx.cmd('skip', 400); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);

    // Bob part puis revient : message de retour avec son score et objet « prêt » de nouveau dans la barre.
    const markAdmin = ctx.admin.mark();
    await ctx.players.Bob.quit();
    await ctx.admin.waitFor('chat', (e) => e.text.includes("Bob s'est déconnecté"), { since: markAdmin, label: 'annonce du départ de Bob' });
    const bob = await Client.connect('Bob', ctx.opts);
    ctx.players.Bob = bob;
    ctx.everyone[ctx.everyone.findIndex((c) => c.name === 'Bob')] = bob;
    await bob.waitFor('chat', (e) => e.text.includes('Tu es de retour') && e.text.includes('100 points'), { label: 'message de retour avec le score' });
    await bob.waitUntil(() => bob.hotbar(4) === 'red_concrete', { label: 'objet « pas prêt » rendu à Bob' });

    // Tout le monde sauf Bob se met prêt, puis Bob repart : ça ne bloque pas, le décompte démarre.
    for (const c of [ctx.admin, ctx.players.Alice, ctx.players.Carol]) {
      c.bot.setQuickBarSlot(4);
      c.bot.activateItem();
      await c.waitUntil(() => c.hotbar(4) === 'lime_concrete', { label: `${c.name} prêt` });
    }
    const mark = ctx.admin.mark();
    await ctx.players.Bob.quit();
    await ctx.admin.waitFor('chat', (e) => e.text.includes("Bob s'est déconnecté"), { since: mark, label: 'second départ de Bob' });
    await ctx.waitPhase('RUNNING', 15000); // sans le timeout de 60 s : le décompte s'est lancé tout seul
    await ctx.waitPhase('VOTE', 15000);
    const ranking = ctx.admin.texts('chat', mark).join(' | ');
    assert.match(ranking, /4\. Bob : \+10 points \(absent\)/, `Bob doit être dernier : ${ranking}`);
    await ctx.cmd('skip', 400);
    await ctx.waitNoGame(15000);

    // Bob revient hors partie : joueur comme avant.
    const back = await Client.connect('Bob', ctx.opts);
    ctx.players.Bob = back;
    ctx.everyone[ctx.everyone.findIndex((c) => c.name === 'Bob')] = back;
    await sleep(500);
    assert.notEqual(back.gameMode(), 'spectator', 'Bob n\'est pas spectateur hors partie');
  },
};
