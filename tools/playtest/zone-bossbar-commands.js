// Run: testserver.py --project celestcombatxtra-1.21.11 bots tools/playtest/zone-bossbar-commands.js
// Edits the server's config.yml while running and puts it back at the end.
const fs = require('fs');
module.exports = async (t) => {
  const file = t.serverDir + '/plugins/CelestCombat-Xtra/config.yml';
  const original = fs.readFileSync(file, 'utf8');
  const base = original.replace(/\r\n/g, '\n');
  const set = (s, section, key, value) => {
    const i = s.search(new RegExp(`^${section}:`, 'm'));
    const j = s.indexOf(`\n  ${key}:`, i);
    return s.slice(0, j) + s.slice(j).replace(/^\n( +[^:]+:)[^\n]*/, `\n$1 ${value}`);
  };
  const load = async (s) => { fs.writeFileSync(file, s); await t.rcon('celestcombat reload'); await t.sleep(1500); };
  const newbie = (on) => set(base, 'newbie_protection', 'enabled', on);
  try {
    await t.setup({ op: ['Alpha'] });
    const A = await t.bot('Alpha'), B = await t.bot('Beta');
    const watch = (bot) => {
      const bars = new Map();
      bot._client.on('boss_bar', (p) => {
        if (p.action === 0 || (p.action === 3 && bars.has(p.entityUUID))) bars.set(p.entityUUID, t.textOf(p.title));
        if (p.action === 1) bars.delete(p.entityUUID);
      });
      return () => [...bars.values()].filter((x) => /Protection/i.test(x)).length;
    };
    await t.rcon('execute in overworld run forceload add 300 300');
    await t.sleep(3000); // the floor can only be placed once the chunks have loaded
    await t.rcon('execute in overworld run fill 296 199 296 316 199 304 stone');
    const floor = await t.rcon('execute in overworld if block 300 199 300 stone if block 314 199 300 stone');
    if (!/passed/i.test(floor)) throw new Error('floor missing: ' + floor);
    const go = (n, x) => t.rcon(`execute in overworld run tp ${n} ${x} 200 300`);
    await go('Alpha', 314); await go('Beta', 314); await t.sleep(1500);

    await t.test('boss bar', async () => {
      await load(newbie(true));
      const count = watch(B);
      await t.rcon('celestcombat newbieProtection remove Beta');
      await t.rcon('celestcombat newbieProtection give Beta'); await t.sleep(1500);
      t.check('bar shows when protected', count() === 1, `${count()} bars`);
      await load(newbie(false)); await t.sleep(1000);
      t.check('bar goes when protection is turned off', count() === 0, `${count()} bars`);
      await load(newbie(true)); await t.sleep(1000);
      t.check('one bar returns when turned back on', count() === 1, `${count()} bars`);
      await load(newbie(true)); await t.sleep(1000);
      t.check('plain reload leaves exactly one bar', count() === 1, `${count()} bars`);
      await t.rcon('celestcombat newbieProtection remove Beta'); await t.sleep(1500);
      t.check('bar goes when protection is removed', count() === 0, `${count()} bars`);
    });

    await t.test('zone message', async () => {
      let s = set(newbie(false), 'pois', 'enabled', 'true');
      const i = s.indexOf('\n  definitions:', s.search(/^pois:/m)) + '\n  definitions:'.length;
      s = s.slice(0, i) + '\n    test_zone:\n      name: "Test Zone"\n      world: world\n      type: cuboid\n      min: { x: 296, y: 190, z: 290 }\n      max: { x: 305, y: 220, z: 310 }' + s.slice(i).replace(/^[^\n]*/, '');
      await load(s);
      await go('Beta', 300); await t.sleep(1500);
      const inZone = await t.cmd(B, '/spawn');
      t.check('zone message names the zone, no 0s', /Leave Test Zone first/.test(inZone) && !/0s/.test(inZone), inZone);
      await go('Beta', 314); await t.sleep(1500);
      await t.rcon('celestcombat removeTag all');
      await t.rcon('celestcombat tag Alpha Beta'); await t.sleep(300);
      const timed = await t.cmd(B, '/spawn');
      t.check('normal combat still shows the seconds', /Wait [1-9]\d*s until combat ends/.test(timed), timed);
    });

    await t.test('case', async () => {
      await load(newbie(false));
      for (const sub of ['removetag player Beta', 'REMOVETAG PLAYER Beta', 'removeTag player Beta']) {
        await t.rcon('celestcombat tag Alpha Beta'); await t.sleep(300);
        const before = await t.cmd(B, '/spawn');
        const out = await t.cmd(A, `/ccx ${sub}`);
        const after = await t.cmd(B, '/spawn');
        t.check(`/ccx ${sub} clears the tag`, /until combat ends/.test(before) && !/until combat ends/.test(after), t.short ? t.short(out) : out.slice(0, 120));
      }
      const right = await t.cmd(A, '/ccx killReward clearAll');
      const lower = await t.cmd(A, '/ccx killreward clearall');
      t.check('killreward clearall matches killReward clearAll', right !== '' && lower === right && !/Usage/i.test(right), `${right.slice(0, 80)} / ${lower.slice(0, 80)}`);
      const help = await t.cmd(A, '/ccx nonsense');
      t.check('unknown subcommand still shows help', /removeTag/.test(help));
    });
  } finally {
    await load(original);
    await t.rcon('deop Alpha');
    await t.rcon('execute in overworld run forceload remove 300 300');
  }
};
