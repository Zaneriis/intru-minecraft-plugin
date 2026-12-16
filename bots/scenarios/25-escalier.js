'use strict';
// L'escalier de la minorité : on délimite un panneau (29 × 21 blocs, 1 d'épaisseur) et on pose l'arène (15 spawns,
// deux coins de panneau, un spectateur), puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète, panneau monté
// (verre teinté, arrivée en verre jaune, rangée des têtes dégagée, colonnes centrées), titre du tour et objets 1, 3, 5
// dans la barre, pouvoir de l'intrus annoncé à lui seul, puis fin de l'épreuve : panneau remis à neuf, tout retiré.
// Le clic droit sur les objets n'est pas joué (Mineflayer ne déclenche pas l'interaction traduite par Via) : les choix et
// la montée sont couverts par les tests unitaires (EscalierGameTest) et par la checklist manuelle de la PR.
const assert = require('node:assert/strict');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const WALL_X = 500;
const WALL_Z = 500;
const WALL_BOTTOM = -50; // bloc de la rangée des têtes
const WALL_TOP = WALL_BOTTOM + 20; // bloc de l'arrivée (la 20e case)

module.exports = {
  name: "L'escalier de la minorité : panneau, objets de choix, pouvoir de l'intrus, tout remis à neuf",
  timeout: 300000,
  async run(ctx) {
    const game = 'escalier';
    const bob = ctx.players.Bob;
    const isBlock = async (x, y, z, block, word) =>
      (await ctx.raw(`/execute if block ${x} ${y} ${z} ${block} run tellraw Admin {"text":"${word}"}`, 400)).some((t) => t.includes(word));

    // 0. La zone est chargée en permanence : sans cela les /setblock hors de portée des bots échouent (« position non chargée »).
    await ctx.raw('/forceload add 470 495 535 535', 400);

    // 1. Le décor : deux blocs de coin (x 500 à 528, y -50 à -30), deux briques témoins (une dans la colonne 511, une dans le blanc 512),
    // 15 spawns, un spectateur.
    await ctx.raw(`/setblock ${WALL_X} ${WALL_BOTTOM} ${WALL_Z} minecraft:stone_bricks`, 300);
    await ctx.raw(`/setblock ${WALL_X + 28} ${WALL_TOP} ${WALL_Z} minecraft:stone_bricks`, 300);
    await ctx.raw(`/setblock 511 ${WALL_BOTTOM + 1} ${WALL_Z} minecraft:stone_bricks`, 300);
    await ctx.raw(`/setblock 512 ${WALL_BOTTOM + 1} ${WALL_Z} minecraft:stone_bricks`, 300);
    for (let i = 0; i < 15; i++) await ctx.placeAt(480.5 + i, Y, 520.5, `point poser ${game} spawn`);
    await ctx.placeAt(500.5, Y, 530.5, `point poser ${game} spectateur`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ L'escalier de la minorité/, `le panneau manque. ${lines}`);
    // Les coins : l'admin se tient sur le bloc du coin bas, puis sur celui du coin haut.
    await ctx.placeAt(WALL_X + 0.5, WALL_BOTTOM + 1, WALL_Z + 0.5, `point poser ${game} mur_coin`);
    await ctx.placeAt(WALL_X + 28.5, WALL_TOP + 1, WALL_Z + 0.5, `point poser ${game} mur_coin`);
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ L'escalier de la minorité/, lines);

    // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, l'épreuve démarre.
    const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
    assert.match(answer, /Intrus imposé : Bob/, answer);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 300);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);

    // 3. Le panneau est monté pour 4 joueurs : colonnes centrées (7 blocs sur 29 : début à 11), une sur deux.
    for (const x of [511, 513, 515, 517]) {
      assert.ok(await isBlock(x, WALL_BOTTOM, WALL_Z, 'minecraft:air', 'HEAD_ROW'), `rangée des têtes dégagée en x = ${x}`);
      assert.ok(await isBlock(x, WALL_BOTTOM + 1, WALL_Z, 'minecraft:tinted_glass', 'GLASS_OK'), `verre teinté en x = ${x}`);
      assert.ok(await isBlock(x, WALL_TOP, WALL_Z, 'minecraft:yellow_stained_glass', 'FINISH_OK'), `arrivée en x = ${x}`);
    }
    assert.ok(await isBlock(512, WALL_BOTTOM + 1, WALL_Z, 'minecraft:stone_bricks', 'GAP_OK'), 'le blanc entre deux colonnes est intact');
    assert.ok(await isBlock(510, WALL_BOTTOM + 1, WALL_Z, 'minecraft:air', 'EDGE_OK'), 'hors des colonnes utilisées, rien n\'a changé');

    // 4. Le premier tour : titre, objets 1, 3 et 5 dans la barre, pouvoir de l'intrus annoncé à lui seul.
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text === 'Tour 1', { timeout: 30000, label: `titre du tour pour ${c.name}` });
      await c.waitUntil(() => [3, 4, 5].every((slot) => c.hotbar(slot) === 'paper'), { timeout: 10000, label: `objets de choix de ${c.name}` });
    }
    await bob.waitFor('actionbar', (e) => /tu vois les choix des autres/.test(e.text), { timeout: 10000, label: "pouvoir de l'intrus" });
    assert.ok(!ctx.players.Alice.find('actionbar', (e) => /tu vois les choix des autres/.test(e.text)), "Alice ne voit pas le pouvoir de l'intrus");
    assert.ok(!ctx.admin.find('chat', (e) => /Exception|erreur interne/i.test(e.text)), 'aucune erreur dans le chat pendant l\'épreuve');

    // 5. On termine l'épreuve : le panneau est remis à neuf.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    assert.ok(await isBlock(511, WALL_BOTTOM + 1, WALL_Z, 'minecraft:stone_bricks', 'RESTORED_OK'), 'le panneau est remis à neuf');
    assert.ok(await isBlock(511, WALL_TOP, WALL_Z, 'minecraft:air', 'RESTORED_TOP'), "l'arrivée aussi");
    await ctx.cmd('stop', 500);

    // 6. Pas de trace : points retirés, blocs témoins effacés.
    await ctx.placeAt(WALL_X + 0.5, WALL_BOTTOM + 1, WALL_Z + 0.5, `point retirer ${game} mur_coin`);
    await ctx.placeAt(WALL_X + 28.5, WALL_TOP + 1, WALL_Z + 0.5, `point retirer ${game} mur_coin`);
    for (let i = 0; i < 15; i++) await ctx.placeAt(480.5 + i, Y, 520.5, `point retirer ${game} spawn`);
    await ctx.placeAt(500.5, Y, 530.5, `point retirer ${game} spectateur`);
    for (const [x, y] of [[WALL_X, WALL_BOTTOM], [WALL_X + 28, WALL_TOP], [511, WALL_BOTTOM + 1], [512, WALL_BOTTOM + 1]]) {
      await ctx.raw(`/setblock ${x} ${y} ${WALL_Z} minecraft:air`, 300);
    }
    await ctx.raw('/forceload remove 470 495 535 535', 400);
    lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Spawn joueur 0\/15/, lines);
  },
};
