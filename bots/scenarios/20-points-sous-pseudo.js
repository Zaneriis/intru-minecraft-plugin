'use strict';
// Points sous les pseudos : l'objectif « intrus_points » s'affiche sous le pseudo (emplacement « below name »)
// dans la salle du conseil, disparaît dans l'arène, revient au vote, et est retiré à la fin de la partie.
const assert = require('node:assert/strict');

// Emplacement « sous le pseudo » : 2, selon la version du protocole, nombre ou nom.
const isBelowName = (e) => e.position === '2' || /below/i.test(e.position);

/** Dernier état de l'emplacement sous le pseudo vu par le client : nom de l'objectif, ou '' s'il est vide. */
function belowName(client, since) {
  const last = client.all('score_display', since).filter(isBelowName).pop();
  return last ? last.name : null;
}

/** Attend (le fondu au noir précède la téléportation) que l'emplacement soit à la valeur voulue, sinon échoue avec les paquets vus. */
async function expectBelowName(client, since, wanted, label) {
  const ok = () => (belowName(client, since) === 'intrus_points') === wanted;
  try {
    await client.waitUntil(ok, { timeout: 6000, label });
  } catch (e) {
    assert.fail(`${label} — paquets de scoreboard vus : ${client.texts('score_raw', since).join(' | ') || 'aucun'}`);
  }
}

module.exports = {
  name: 'Points sous les pseudos : visibles au conseil et au vote, cachés dans l\'arène, retirés à la fin',
  timeout: 120000,
  async run(ctx) {
    const watcher = ctx.admin;
    const from = watcher.mark();
    await ctx.cmd('config rounds 1');
    await ctx.cmd('start', 300);
    await ctx.waitStatus(/étape COUNCIL/, 30000);
    await expectBelowName(watcher, from, true, 'points visibles dans la salle du conseil');

    await ctx.cmd('skip', 300); // rôle puis roue
    await ctx.waitStatus(/étape WHEEL/, 5000);
    await ctx.cmd('skip', 300); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    await expectBelowName(watcher, from, false, 'points cachés dans l\'arène');

    await ctx.cmd('skip', 300); // l'épreuve démarre
    await ctx.waitPhase('VOTE', 20000);
    await expectBelowName(watcher, from, true, 'points de nouveau visibles pour le vote');

    await ctx.cmd('skip', 300); // fin du vote, fin de la partie
    await ctx.waitNoGame(30000);
    await expectBelowName(watcher, from, false, 'points retirés à la fin de la partie');
    await ctx.cmd('config rounds 1');
  },
};
