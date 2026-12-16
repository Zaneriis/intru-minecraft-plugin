'use strict';
// Le socle du kit de setup : la salle du conseil et les arènes se posent en jeu, /intrus verifier dit ce qui manque,
// /intrus start refuse tant que la salle du conseil n'est pas posée. Ce scénario pose aussi les points dont les
// scénarios suivants ont besoin (salle du conseil à x≈100, épreuves de test à x≈200, spectateurs à x≈150 et 250).
const assert = require('node:assert/strict');

const Y = -60;

module.exports = {
  name: 'Poser la salle du conseil et les arènes, /intrus verifier, lancement refusé sans salle',
  timeout: 120000,
  async run(ctx) {
    // Rien n'est posé : verifier le dit, start refuse et explique pourquoi.
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Salle du conseil/, lines);
    assert.match(lines, /Spawn du conseil 0\/1/, lines);
    assert.match(lines, /à compléter/, lines);
    lines = (await ctx.cmd('start', 800)).join(' | ');
    assert.match(lines, /salle du conseil n'est pas posée/, lines);
    assert.match(await ctx.status(), /Aucune partie/);

    // Les types et les maximums sont contrôlés.
    lines = (await ctx.cmd('point poser commun n_importe_quoi')).join(' | ');
    assert.match(lines, /Type de point inconnu/, lines);
    assert.match(lines, /conseil_spawn/, lines);

    // Salle du conseil : un spawn, 15 places, un point spectateur général.
    await ctx.placeAt(100.5, Y, 90.5, 'point poser commun conseil_spawn');
    lines = (await ctx.cmd('point poser commun conseil_spawn', 150)).join(' | ');
    assert.match(lines, /déjà 1\/1/, lines); // le maximum est respecté
    for (let i = 0; i < 15; i++) {
      await ctx.placeAt(100.5 + i, Y, 100.5, 'point poser commun conseil_place');
    }
    await ctx.placeAt(150.5, Y, 100.5, 'point poser commun spectateur');
    lines = (await ctx.cmd('point liste commun')).join(' | ');
    assert.match(lines, /Place du conseil ✓/, lines);

    // Les épreuves de test : 4 spawns et un point spectateur chacune (elles n'ont pas besoin d'être complètes).
    for (const game of ['test-a', 'test-b', 'test-c']) {
      for (let i = 0; i < 4; i++) {
        await ctx.placeAt(200.5 + i, Y, 200.5, `point poser ${game} spawn`);
      }
      await ctx.placeAt(250.5, Y, 200.5, `point poser ${game} spectateur`);
    }

    // Retirer enlève le point le plus proche.
    await ctx.placeAt(114.5, Y, 100.5, 'point retirer commun conseil_place');
    lines = (await ctx.cmd('point liste commun')).join(' | ');
    assert.match(lines, /Place du conseil 14\/15/, lines);
    await ctx.placeAt(114.5, Y, 100.5, 'point poser commun conseil_place');

    // Tout est posé : verifier est content, et le lancement n'est plus refusé pour la salle du conseil.
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ Salle du conseil/, lines);
    // Les vraies épreuves (Le bon bloc, Tir réflexe, Infection, Les coffres, Le couloir des portes, Woolbow, Sumo, Chrono caché, Trouve ton bloc, L'escalier de la minorité) n'ont pas d'arène posée ici : seules elles restent à compléter.
    assert.match(lines, /✘ Le bon bloc/, lines);
    assert.match(lines, /✘ Tir réflexe/, lines);
    assert.match(lines, /✘ Infection/, lines);
    assert.match(lines, /✘ Les coffres de mémoire/, lines);
    assert.match(lines, /✘ L'escalier de la minorité/, lines);
    assert.match(lines, /✘ Le couloir des portes/, lines);
    assert.match(lines, /✘ Woolbow/, lines);
    assert.match(lines, /✘ Sumo/, lines);
    assert.match(lines, /✘ Chrono caché/, lines);
    assert.match(lines, /✘ Trouve ton bloc/, lines);
    assert.match(lines, /✘ L'escalier de la minorité/, lines);
    assert.match(lines, /10 élément\(s\) à compléter/, lines);
  },
};
