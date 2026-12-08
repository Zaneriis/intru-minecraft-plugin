'use strict';
// PR 2 : /intrus config (liste, lecture, écriture, validation, droits, complétion) et persistance dans config.yml.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { sleep } = require('../lib/client');

const configFile = () => path.join(process.env.SERVER_DIR, 'plugins', 'Intrus', 'config.yml');

module.exports = {
  name: '/intrus config : liste, écriture persistée, valeurs refusées, droits, complétion',
  async run(ctx) {
    // Toutes les clés sont listées avec leur valeur.
    let lines = (await ctx.cmd('config', 900)).join(' | ');
    for (const key of ['rounds', 'start-score', 'placement.step', 'vote.good', 'intrus.mode', 'timing.council-seconds', 'resource-pack.required']) {
      assert.ok(lines.includes(`${key} = `), `clé ${key} absente de /intrus config : ${lines}`);
    }
    assert.match(lines, /rounds = 1/, lines); // valeur de la config de test

    // Écriture : réponse « clé = valeur », enregistrée dans config.yml.
    lines = (await ctx.cmd('config rounds 5')).join(' | ');
    assert.match(lines, /rounds = 5/, lines);
    await sleep(300);
    assert.match(fs.readFileSync(configFile(), 'utf8'), /rounds: 5/, 'config.yml doit contenir rounds: 5');

    // Valeurs refusées : rien ne change.
    lines = (await ctx.cmd('config rounds 0')).join(' | ');
    assert.ok(!/rounds = 0/.test(lines), `rounds 0 aurait dû être refusé : ${lines}`);
    lines = (await ctx.cmd('config intrus.mode au_hasard')).join(' | ');
    assert.ok(!/intrus\.mode = au_hasard/.test(lines), `intrus.mode au_hasard aurait dû être refusé : ${lines}`);
    assert.match((await ctx.cmd('config rounds')).join(' | '), /rounds = 5/);
    assert.match((await ctx.cmd('config intrus.mode')).join(' | '), /intrus\.mode = fixed/);

    // Un joueur non opérateur ne peut pas modifier la config.
    const alice = ctx.players.Alice;
    const mark = alice.mark();
    alice.say('/intrus config rounds 9');
    await alice.waitFor('chat', (e) => e.text.includes("pas la permission"), { since: mark, label: 'refus pour un non-opérateur' });
    assert.match((await ctx.cmd('config rounds')).join(' | '), /rounds = 5/);

    // La complétion propose les sous-commandes puis les clés.
    const complete = async (text) => {
      const res = await ctx.admin.bot.tabComplete(text, true);
      return res.map((r) => String(r.match ?? r));
    };
    const subs = await complete('/intrus ');
    assert.ok(subs.some((s) => s.includes('config')), `config absent de la complétion : ${subs}`);
    const keys = await complete('/intrus config ');
    assert.ok(keys.some((s) => s.includes('rounds')), `rounds absent de la complétion : ${keys}`);

    await ctx.cmd('config rounds 1');
    await sleep(300);
    assert.match(fs.readFileSync(configFile(), 'utf8'), /rounds: 1/);
  },
};
