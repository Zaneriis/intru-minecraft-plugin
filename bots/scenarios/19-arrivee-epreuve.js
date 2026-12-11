'use strict';
// Retour de Léo : après la roue, les joueurs attendent 3 s dans la salle du conseil SANS compte à rebours, puis sont
// téléportés directement sur l'épreuve ; le « prêt » et le 3, 2, 1 se passent ensuite dans l'arène.
const assert = require('node:assert/strict');

module.exports = {
  name: 'Arrivée sur l\'épreuve : 3 s d\'attente sans chrono au conseil, puis téléportation directe',
  timeout: 90000,
  async run(ctx) {
    const alice = ctx.players.Alice;
    const from = alice.mark();
    await ctx.cmd('force test-a', 400);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400); // rôle puis roue : la roue tourne ensuite toute seule
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    await ctx.waitPhase('BRIEFING', 20000);
    const stop = alice.find('sound', (e) => e.desc.includes('dulia:wheel.stop'), from);
    assert.ok(stop, 'la roue s\'est arrêtée');
    // L'arrivée = la téléportation sur les spawns de test-a (x ≈ 200), reçue après la roue.
    const arrival = await alice.waitFor('teleport', (e) => e.t >= stop.t && e.x >= 199 && e.x <= 205, { since: from, label: 'téléportation sur l\'épreuve', timeout: 10000 });
    const gap = arrival.t - stop.t;
    assert.ok(gap >= 5800 && gap <= 9000, `6 s d'attente entre l'arrêt de la roue et la téléportation (mesuré ${gap} ms)`);
    // Pas de compte à rebours de départ avant d'être arrivé.
    const early = alice.all('bossbar_add', from).filter((e) => e.text.includes("L'épreuve démarre") && e.t < arrival.t);
    assert.equal(early.length, 0, 'aucun compte à rebours avant la téléportation');
    await ctx.cmd('stop', 400);
  },
};
