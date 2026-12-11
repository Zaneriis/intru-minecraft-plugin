'use strict';
// Infection : on pose l'arène (15 spawns et un point spectateur), puis on lance l'épreuve avec Bob intrus. Vérifie :
// arène complète, objets de vitesse de l'intrus (invisibles pour les autres) et réglage de la vitesse au clic droit,
// patient zéro tiré après 5 s (jamais l'intrus) avec tête de zombie et armure, contamination par un coup, fin quand
// il ne reste qu'un survivant, puis inventaires rendus et arène retirée.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const game = 'infection';
// Zone libre : x 400 à 414, z 400 (un spawn par bloc) et le spectateur en z 403.
const spawnX = (i) => 400.5 + i;

module.exports = {
  name: 'Infection : patient zéro, contamination par un coup, vitesse de l\'intrus, fin au dernier survivant',
  timeout: 240000,
  async run(ctx) {
    const bob = ctx.players.Bob;
    const placed = [];
    ctx.everyone.forEach((c) => { c.infected = false; });
    try {
      // 1. Le décor : 15 spawns et le point spectateur ; tant qu'il manque quelque chose l'épreuve est incomplète.
      for (let i = 0; i < 15; i++) {
        await ctx.placeAt(spawnX(i), Y, 400.5, `point poser ${game} spawn`);
        placed.push(['spawn', spawnX(i), 400.5]);
      }
      let lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Infection/, `incomplet : le point spectateur manque (${lines})`);
      await ctx.placeAt(400.5, Y, 403.5, `point poser ${game} spectateur`);
      placed.push(['spectateur', 400.5, 403.5]);
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✔ Infection/, lines);

      // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, on arrive dans l'épreuve.
      const before = new Map(ctx.everyone.map((c) => [c, c.hotbar(0)]));
      const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
      assert.match(answer, /Intrus imposé : Bob/, answer);
      await ctx.waitPhase('COUNCIL');
      await ctx.cmd('skip', 300);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('BRIEFING', 10000);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('RUNNING', 10000);
      const mark = ctx.admin.mark();

      // 3. L'intrus a ses 4 objets de vitesse, que les autres ne voient pas.
      const items = ['glass_bottle', 'iron_nugget', 'iron_ingot', 'iron_block'];
      await bob.waitUntil(() => items.every((n, i) => bob.hotbar(i) === n), { label: 'les 4 objets de vitesse de Bob', timeout: 15000 });
      for (const c of ctx.everyone.filter((x) => x !== bob)) {
        assert.ok(!items.includes(c.hotbar(0)), `${c.name} ne reçoit pas les objets de l'intrus`);
      }
      await sleep(1500);
      for (const viewer of ctx.everyone.filter((x) => x !== bob)) {
        await viewer.waitUntil(() => viewer.entityOf('Bob'), { label: `${viewer.name} voit Bob` });
        assert.equal(viewer.seesHeldItem('Bob'), null, `${viewer.name} ne doit pas voir l'objet que tient Bob`);
      }

      // 4. Bob règle sa vitesse : clic droit avec le bloc de fer (×1,5), confirmé dans sa barre d'action.
      bob.bot.setQuickBarSlot(3);
      await sleep(200);
      bob.bot.activateItem();
      await bob.waitFor('actionbar', (e) => e.text.includes('Vitesse ×1,5'), { label: 'vitesse ×1,5 affichée à Bob', timeout: 8000 });

      // 5. Après 5 s, un patient zéro est tiré : jamais Bob. Il porte une tête de zombie et une armure.
      const line = await ctx.admin.waitFor('chat', (e) => /est le patient zéro/.test(e.text), { since: mark, label: 'patient zéro annoncé', timeout: 15000 });
      const zeroName = line.text.replace(/^.*?([A-Za-z0-9_]+) est le patient zéro.*$/, '$1');
      assert.notEqual(zeroName, 'Bob', "l'intrus n'est jamais patient zéro");
      const zero = ctx.byName(zeroName);
      await zero.waitFor('title', (e) => e.text === 'Infecté !', { label: 'titre du patient zéro' });
      await zero.waitUntil(() => zero.bot.inventory.slots[5]?.name === 'zombie_head', { label: 'tête de zombie', timeout: 10000 });
      await zero.waitUntil(() => zero.bot.inventory.slots[6]?.name === 'leather_chestplate', { label: 'plastron en cuir' });

      // 6. Un coup de l'infecté contamine un survivant : titre « Infecté ! », message dans le chat.
      const hit = async (attacker, victim) => {
        const p = attacker.bot.entity.position;
        await ctx.raw(`/tp ${victim.name} ${p.x} ${p.y} ${p.z + 1.2}`, 400);
        for (let attempt = 1; attempt <= 6; attempt++) {
          const m = victim.mark();
          const target = attacker.entityOf(victim.name);
          if (target) attacker.bot.attack(target);
          try {
            await victim.waitFor('title', (e) => e.text === 'Infecté !', { since: m, timeout: 2500 });
            return;
          } catch (e) {
            if (attempt === 6) throw e;
          }
        }
      };
      const survivors = () => ctx.everyone.filter((c) => c !== zero && !c.infected);
      const first = survivors()[0];
      await hit(zero, first);
      first.infected = true;
      const chat = ctx.admin.texts('chat', mark).join(' | ');
      assert.match(chat, new RegExp(`${first.name} a été infecté par ${zero.name}`), chat);
      assert.notEqual(first.gameMode(), 'spectator', 'un infecté reste en jeu');

      // 7. Un deuxième coup : il ne reste qu'un survivant, l'épreuve se termine et la partie passe au vote.
      const second = survivors()[0];
      await hit(first, second);
      second.infected = true;
      await ctx.waitPhase('VOTE', 20000);
      const ranking = ctx.admin.texts('chat', mark).join(' | ');
      assert.match(ranking, /Classement de l'épreuve « Infection »/, ranking);

      // 8. Inventaires rendus : plus de tête de zombie, barre d'origine pour Bob et le patient zéro.
      for (const c of [zero, first, second]) {
        await c.waitUntil(() => !c.bot.inventory.slots[5], { label: `${c.name} n'a plus la tête de zombie`, timeout: 10000 });
      }
      await bob.waitUntil(() => bob.hotbar(0) === before.get(bob), { label: 'barre de Bob rendue' });
      await ctx.cmd('stop', 500);
    } finally {
      ctx.everyone.forEach((c) => { delete c.infected; });
      // Pas de trace : tous les points retirés (sinon l'épreuve resterait dans la roue des autres scénarios).
      for (const [type, x, z] of placed) {
        await ctx.placeAt(x, Y, z, `point retirer ${game} ${type}`);
      }
    }
    const lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Spawn joueur 0\/15/, lines);
  },
};
