'use strict';
// Sumo : on pose la plateforme (deux coins sur le sol, 15 spawns dessus, un spectateur), puis on lance l'épreuve avec Bob
// intrus. Vérifie : arène complète, enclume des pieds lourds dans la seconde main de Bob (invisible pour les autres) et
// bascule au clic droit, coups qui affichent le bonus de recul, plateforme qui rétrécit au bout de 20 s (bord retiré),
// éliminations par chute (Alice, puis les autres), fin au dernier debout, plateforme remise à neuf et seconde main rendue.
// Les bots n'envoient aucun mouvement : une chute se simule avec /tp sous la plateforme.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const game = 'sumo';
// Zone libre : plateforme de 9 × 9 blocs, x 500 à 508 et z 500 à 508 ; le spectateur à côté, en z 512.
const spawn = (i) => [500.5 + (i % 9), Y, 501.5 + Math.floor(i / 9)];

module.exports = {
  name: 'Sumo : pieds lourds de l\'intrus, coups, plateforme qui rétrécit, chutes, fin au dernier debout',
  timeout: 300000,
  async run(ctx) {
    const alice = ctx.players.Alice;
    const bob = ctx.players.Bob;
    const carol = ctx.players.Carol;
    const placed = [];
    const put = async (x, z, type) => {
      await ctx.placeAt(x, Y, z, `point poser ${game} ${type}`);
      placed.push([type, x, z]);
    };
    const isAir = async (x, z) => (await ctx.raw(`/execute if block ${x} -61 ${z} minecraft:air run tellraw Admin {\"text\":\"AIR_HERE\"}`, 450)).some((t) => t.includes('AIR_HERE'));
    try {
      // 1. Le décor : deux coins, 15 spawns et le spectateur ; tant qu'il manque quelque chose l'épreuve est incomplète.
      await put(500.5, 500.5, 'arene_coin');
      await put(508.5, 508.5, 'arene_coin');
      for (let i = 0; i < 15; i++) {
        const [x, , z] = spawn(i);
        await put(x, z, 'spawn');
      }
      let lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Sumo/, `incomplet : le point spectateur manque (${lines})`);
      await put(504.5, 512.5, 'spectateur');
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✔ Sumo/, lines);

      // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, on arrive dans l'épreuve.
      const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
      assert.match(answer, /Intrus imposé : Bob/, answer);
      await ctx.waitPhase('COUNCIL');
      await ctx.cmd('skip', 300);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('BRIEFING', 10000);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('RUNNING', 10000);
      const started = Date.now();

      // 3. Bob a l'enclume dans la seconde main (case 45 de l'inventaire), les autres rien, et personne ne la voit sur lui.
      await bob.waitUntil(() => bob.bot.inventory.slots[45]?.name === 'anvil', { label: "l'enclume dans la seconde main de Bob", timeout: 15000 });
      for (const c of ctx.everyone.filter((x) => x !== bob)) {
        assert.ok(!c.bot.inventory.slots[45], `${c.name} n'a rien dans la seconde main`);
      }
      await sleep(1500);
      for (const viewer of ctx.everyone.filter((x) => x !== bob)) {
        await viewer.waitUntil(() => viewer.entityOf('Bob'), { label: `${viewer.name} voit Bob` });
        assert.ok(!viewer.entityOf('Bob').equipment?.[1], `${viewer.name} ne doit pas voir l'objet que Bob tient en seconde main`);
      }
      await bob.waitFor('actionbar', (e) => e.text.includes('Clic droit : reculer 40 % moins loin'), { label: 'rappel du pouvoir à Bob', timeout: 10000 });

      // 4. Bob bascule ses pieds lourds au clic droit de la seconde main : actifs, puis coupés après le délai.
      let m = bob.mark();
      bob.bot.activateItem(true);
      await bob.waitFor('actionbar', (e) => e.text.includes('Pieds lourds : actifs'), { since: m, label: 'pieds lourds actifs', timeout: 8000 });
      await sleep(900);
      m = bob.mark();
      bob.bot.activateItem(true);
      await bob.waitFor('actionbar', (e) => e.text.includes('Pieds lourds : coupés'), { since: m, label: 'pieds lourds coupés', timeout: 8000 });

      // 5. Un coup d'Alice sur Carol : aucun dégât, et la barre d'action d'Alice montre le bonus de recul.
      const hit = async (attacker, victim) => {
        const p = attacker.bot.entity.position;
        await ctx.raw(`/tp ${victim.name} ${p.x} ${p.y} ${p.z + 1.2}`, 400);
        for (let attempt = 1; attempt <= 6; attempt++) {
          const mark = attacker.mark();
          const target = attacker.entityOf(victim.name);
          if (target) attacker.bot.attack(target);
          try {
            await attacker.waitFor('actionbar', (e) => /^\+\d,\d\d \| \d+%$/.test(e.text), { since: mark, timeout: 2500 });
            return;
          } catch (e) {
            if (attempt === 6) throw e;
          }
        }
      };
      await hit(alice, carol);
      const bar = alice.texts('actionbar').filter((t) => /^\+\d,\d\d \| \d+%$/.test(t)).pop();
      assert.equal(bar, '+0,00 | 4%', `premier coup d'Alice : ${bar}`);
      assert.notEqual(carol.gameMode(), 'spectator', 'un joueur frappé reste en jeu');

      // 6. Au bout de 20 s la plateforme perd son bord : la colonne x = 500 disparaît, le centre reste.
      assert.ok(!(await isAir(500, 504)), 'le bord est encore là au début');
      let gone = false;
      const deadline = started + 20000 + 3000 + 15000;
      while (!gone && Date.now() < deadline) {
        gone = await isAir(500, 504);
        if (!gone) await sleep(500);
      }
      assert.ok(gone, 'le bord de la plateforme a disparu après 20 s + 3 s de clignotement');
      assert.ok(!(await isAir(504, 504)), 'le centre de la plateforme reste');

      // 7. Alice tombe : titre « Éliminé », message dans le chat, la partie continue.
      const mark = ctx.admin.mark();
      await ctx.raw('/tp Alice 504.5 -70 504.5', 300);
      await alice.waitFor('title', (e) => e.text === 'Éliminé', { label: "titre d'Alice", timeout: 8000 });
      await ctx.admin.waitFor('chat', (e) => /Alice est tombé/.test(e.text), { since: mark, label: 'Alice est tombée', timeout: 8000 });
      assert.equal(alice.gameMode(), 'spectator', 'un éliminé regarde en spectateur');

      // 8. Tous les autres sauf Bob tombent : l'épreuve se termine, la partie passe au vote.
      await ctx.raw('/tp @a[name=!Bob,gamemode=!spectator] 504.5 -70 504.5', 400);
      await ctx.waitPhase('VOTE', 20000);
      const ranking = ctx.admin.texts('chat', mark).join(' | ');
      assert.match(ranking, /Classement de l'épreuve « Sumo »/, ranking);

      // 9. Tout est rendu : bord de la plateforme remis, seconde main de Bob vide, Alice de nouveau en jeu.
      let back = false;
      for (let i = 0; i < 20 && !back; i++) {
        back = !(await isAir(500, 504));
        if (!back) await sleep(500);
      }
      assert.ok(back, 'la plateforme est remise à neuf');
      await bob.waitUntil(() => !bob.bot.inventory.slots[45], { label: 'seconde main de Bob rendue', timeout: 10000 });
      await ctx.cmd('stop', 500);
    } finally {
      // Pas de trace : tous les points retirés (sinon l'épreuve resterait dans la roue des autres scénarios).
      for (const [type, x, z] of placed) {
        await ctx.placeAt(x, Y, z, `point retirer ${game} ${type}`);
      }
    }
    const lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Spawn joueur 0\/15/, lines);
  },
};
