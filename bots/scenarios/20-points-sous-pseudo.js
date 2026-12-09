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

module.exports = {
  name: 'Points sous les pseudos : visibles au conseil et au vote, cachés dans l\'arène, retirés à la fin',
  timeout: 120000,
  async run(ctx) {
    const watcher = ctx.admin;
    const from = watcher.mark();
    await ctx.cmd('config rounds 1');
    await ctx.cmd('start', 300);
    await ctx.waitStatus(/étape COUNCIL/, 30000);
    assert.equal(belowName(watcher, from), 'intrus_points', 'points visibles dans la salle du conseil');

    await ctx.cmd('skip', 300); // rôle puis roue
    await ctx.waitStatus(/étape WHEEL/, 5000);
    await ctx.cmd('skip', 300); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    assert.notEqual(belowName(watcher, from), 'intrus_points', 'points cachés dans l\'arène');

    await ctx.cmd('skip', 300); // l'épreuve démarre
    await ctx.waitPhase('VOTE', 20000);
    assert.equal(belowName(watcher, from), 'intrus_points', 'points de nouveau visibles pour le vote');

    await ctx.cmd('skip', 300); // fin du vote, fin de la partie
    await ctx.waitNoGame(30000);
    assert.notEqual(belowName(watcher, from), 'intrus_points', 'points retirés à la fin de la partie');
    await ctx.cmd('config rounds 1');
  },
};
