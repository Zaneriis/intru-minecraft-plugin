'use strict';
// Une partie d'une manche jouée en temps réel, sans /intrus skip : tout ce que les joueurs reçoivent
// (PR 4 : affichages communs, PR 4 bis : système « prêt »).
const assert = require('node:assert/strict');

const FADE = '';
const WHEEL_ARROW = '';


module.exports = {
  name: 'Partie complète : fondu, présentation, rôle, roue, prêt, décompte, vainqueur',
  timeout: 200000,
  async run(ctx) {
    const marks = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    const since = (c) => marks.get(c);
    await ctx.cmd('start', 300);

    // Étape 2 : fondu au noir, puis le présentateur parle à tout le monde (chat + son), sans boss bar.
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text.includes(FADE), { since: since(c), label: 'fondu au noir' });
      await c.waitFor('chat', (e) => e.text.includes('Présentateur : Bienvenue'), {
        since: since(c),
        label: 'première phrase du présentateur',
      });
      await c.waitFor('sound', (e) => e.desc.includes('dulia:presenter.talk'), { since: since(c), label: 'son du présentateur' });
      await c.waitFor('actionbar', () => true, { since: since(c), label: 'image du présentateur (barre d\'action)' });
      assert.equal(c.all('bossbar_add', since(c)).filter((e) => e.text.includes('Présentation')).length, 0, 'plus de boss bar d\'attente');
    }

    // Étape 3 : seul l'intrus apprend son rôle (titre et son), après la présentation.
    await ctx.waitUntilAny(() => ctx.everyone.some((c) => c.find('title', (e) => e.text.includes("Tu es l'intrus"), since(c))), {
      timeout: 70000, // le discours du présentateur dure une quarantaine de secondes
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
    await alice.waitUntil(() => alice.nameMarks() >= 4, { label: 'marques devant les 4 pseudos' });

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
    await alice.waitUntil(() => alice.nameMarks() === 0, { label: 'indicateurs retirés' });

    // Étape 10 : la partie se termine, titre du vainqueur pour tout le monde.
    await ctx.waitNoGame(60000);
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text === 'Vainqueur', { since: since(c), label: 'titre « Vainqueur »' });
      await c.waitFor('sound', (e) => e.desc.includes('dulia:game.victory'), { since: since(c), label: 'son de victoire' });
      const added = c.all('bossbar_add', since(c)).length;
      const removed = c.all('bossbar_remove', since(c)).length;
      assert.equal(removed, added, `${c.name} : boss bars ajoutées (${added}) et retirées (${removed}) doivent correspondre`);
    }

    // Le chat commun : classement de l'épreuve, classement final et vainqueur (PR 3).
    const said = ctx.admin.texts('chat', since(ctx.admin)).join(' | ');
    for (const text of ["Classement de l'épreuve", 'Classement général', 'Classement final', 'Vainqueur : ']) {
      assert.ok(said.includes(text), `« ${text} » absent du chat : ${said}`);
    }

    // Téléportations réelles : salle du conseil (une place par joueur), puis l'épreuve, puis retour au conseil,
    // toujours entre deux fondus au noir (le fondu d'entrée, la téléportation, le fondu de sortie).
    const teleportsOf = (c) => c.all('teleport', since(c)).filter((e) => e.id !== undefined);
    for (const c of ctx.everyone) {
      const tps = teleportsOf(c);
      assert.ok(tps.length >= 3, `${c.name} : ${tps.length} téléportation(s) au lieu de 3 (conseil, épreuve, conseil)`);
      const [council, arena] = tps;
      assert.ok(council.x >= 100 && council.x <= 114.6 && council.z === 100.5, `${c.name} : place du conseil attendue, reçu ${JSON.stringify(council)}`);
      assert.ok(arena.x >= 200 && arena.x <= 203.6 && arena.z === 200.5, `${c.name} : spawn d'épreuve attendu, reçu ${JSON.stringify(arena)}`);
      for (const tp of tps.slice(0, 3)) {
        const fadeBefore = c.log.slice(0, tp.i).reverse().find((e) => e.kind === 'title' && e.text.includes(FADE));
        const fadeAfter = c.log.slice(tp.i + 1).find((e) => e.kind === 'title' && e.text.includes(FADE));
        assert.ok(fadeBefore && fadeBefore.i > since(c) - 1, `${c.name} : pas de fondu au noir avant la téléportation`);
        assert.ok(fadeAfter, `${c.name} : pas de retour de l'image après la téléportation`);
      }
    }
    const councilPlaces = ctx.everyone.map((c) => teleportsOf(c)[0].x);
    assert.equal(new Set(councilPlaces).size, ctx.everyone.length, `une place du conseil par joueur : ${councilPlaces}`);
  },
};
