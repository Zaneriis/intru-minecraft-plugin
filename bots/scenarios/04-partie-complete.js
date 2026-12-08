'use strict';
// Une partie d'une manche jouée en temps réel, sans /intrus skip : tout ce que les joueurs reçoivent
// (PR 4 : affichages communs, PR 4 bis : système « prêt »).
const assert = require('node:assert/strict');

const FADE = '';
const WHEEL_ARROW = '';

const textDisplays = (c) => Object.values(c.bot.entities).filter((e) => e.name === 'text_display').length;

module.exports = {
  name: 'Partie complète : fondu, présentation, rôle, roue, prêt, décompte, vainqueur',
  timeout: 150000,
  async run(ctx) {
    const marks = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    const since = (c) => marks.get(c);
    await ctx.cmd('start', 300);

    // Étape 2 : fondu au noir et présentation en boss bar, pour tout le monde.
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text.includes(FADE), { since: since(c), label: 'fondu au noir' });
      await c.waitFor('bossbar_add', (e) => e.text.includes('Présentation du mode'), {
        since: since(c),
        label: 'boss bar de présentation',
      });
    }

    // Étape 3 : seul l'intrus apprend son rôle (titre et son), après la présentation.
    await ctx.waitUntilAny(() => ctx.everyone.some((c) => c.find('title', (e) => e.text.includes("Tu es l'intrus"), since(c))), {
      timeout: 20000,
      label: 'titre de rôle reçu par quelqu\'un',
    });
    await new Promise((r) => setTimeout(r, 500)); // laisse le temps aux autres de le recevoir s'ils devaient
    const withRole = ctx.everyone.filter((c) => c.find('title', (e) => e.text.includes("Tu es l'intrus"), since(c)));
    assert.equal(withRole.length, 1, `un seul joueur doit recevoir le titre de rôle, reçu par : ${withRole.map((c) => c.name)}`);
    const intrus = withRole[0];
    const withRoleSound = ctx.everyone.filter((c) => c.find('sound', (e) => e.desc.includes('dulia:intrus.role'), since(c)));
    assert.deepEqual(withRoleSound.map((c) => c.name), [intrus.name], 'le son de rôle ne va qu\'à l\'intrus');

    // La roue : tout le monde la voit, avec ses ticks et son arrêt.
    for (const c of ctx.everyone) {
      await c.waitFor('subtitle', (e) => e.text.includes(WHEEL_ARROW), { since: since(c), label: 'roue (flèche)' });
      await c.waitFor('sound', (e) => e.desc.includes('dulia:wheel.tick'), { since: since(c), label: 'tick de la roue' });
      await c.waitFor('sound', (e) => e.desc.includes('dulia:wheel.stop'), { since: since(c), label: 'arrêt de la roue' });
    }

    // Étape 4 : l'objet « prêt » rouge dans la barre, une croix au-dessus de chaque tête.
    await ctx.waitPhase('BRIEFING');
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(4) === 'red_concrete', { label: `objet « pas prêt » de ${c.name}` });
    }
    const alice = ctx.players.Alice;
    await alice.waitUntil(() => textDisplays(alice) >= 3, { label: 'indicateurs au-dessus des 3 autres joueurs' });

    // Chacun clique : l'objet passe au vert. Quand le dernier a cliqué, décompte 3, 2, 1.
    const clickMarks = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    for (const c of ctx.everyone) {
      c.bot.setQuickBarSlot(4);
      c.bot.activateItem();
      await c.waitUntil(() => c.hotbar(4) === 'lime_concrete', { label: `${c.name} passe « prêt »` });
    }
    for (const c of ctx.everyone) {
      for (const n of ['3', '2', '1']) {
        await c.waitFor('title', (e) => e.text === n, { since: clickMarks.get(c), label: `décompte ${n}` });
      }
      await c.waitFor('bossbar_add', (e) => e.text.includes("L'épreuve démarre"), { since: clickMarks.get(c) });
    }

    // L'épreuve démarre : les objets « prêt » disparaissent.
    await ctx.waitPhase('RUNNING', 10000);
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(4) === null, { label: `objet « prêt » retiré de ${c.name}` });
    }
    await alice.waitUntil(() => textDisplays(alice) === 0, { label: 'indicateurs retirés' });

    // Étape 10 : la partie se termine, titre du vainqueur pour tout le monde.
    await ctx.waitNoGame(60000);
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text === 'Vainqueur', { since: since(c), label: 'titre « Vainqueur »' });
      await c.waitFor('sound', (e) => e.desc.includes('dulia:game.victory'), { since: since(c), label: 'son de victoire' });
      const added = c.all('bossbar_add', since(c)).length;
      const removed = c.all('bossbar_remove', since(c)).length;
      assert.equal(removed, added, `${c.name} : boss bars ajoutées (${added}) et retirées (${removed}) doivent correspondre`);
    }
  },
};
