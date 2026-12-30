// Run: testserver.py --project celestcombatxtra-1.21.11 bots tools/playtest/enchant-limiter.js
// Needs enchant_limiter.enabled: true, violation_action: REVERT, limits sharpness: 5, protection: 4, looting: 2
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const SHARP = `diamond_sword[enchantments={"minecraft:sharpness":255}]`;
module.exports = async (t) => {
  await t.setup({ op: [] });
  await t.rcon('deop Alpha');
  const A = await t.bot('Alpha');
  let book = false;
  const level = async (slot, ench) => {
    const comp = slot === 'Inventory[0]' && ench === 'sharpness' && book ? 'stored_enchantments' : 'enchantments';
    const out = await t.rcon(`data get entity Alpha ${slot}.components."minecraft:${comp}"."minecraft:${ench}"`);
    const m = out.match(/data: (\d+)/);
    return m ? Number(m[1]) : out;
  };
  const clear = async () => { await t.rcon('minecraft:clear Alpha'); await wait(300); };
  const expect = async (name, slot, ench, want) => {
    await wait(700);
    const got = await level(slot, ench);
    t.check(name, got === want, `level ${got}, want ${want}`);
  };

  await t.test('give', async () => {
    await clear();
    await t.rcon(`minecraft:give Alpha ${SHARP}`);
    await expect('/give sharpness 255 is clamped', 'Inventory[0]', 'sharpness', 5);
  });
  await t.test('replace', async () => {
    await clear();
    await t.rcon('minecraft:item replace entity Alpha armor.chest with diamond_chestplate[enchantments={"minecraft:protection":200}]');
    await expect('armor set directly is clamped', 'equipment.chest', 'protection', 4);
    await t.rcon(`minecraft:item replace entity Alpha weapon.offhand with ${SHARP}`);
    await expect('offhand set directly is clamped', 'equipment.offhand', 'sharpness', 5);
  });
  await t.test('book', async () => {
    await clear();
    book = true;
    await t.rcon('minecraft:give Alpha enchanted_book[stored_enchantments={"minecraft:sharpness":255}]');
    await expect('stored enchant is clamped', 'Inventory[0]', 'sharpness', 5);
    book = false;
  });
  await t.test('pickup', async () => {
    await clear();
    await t.rcon(`execute at Alpha run summon item ~ ~ ~ {Item:{id:"minecraft:diamond_sword",count:1,components:{"minecraft:enchantments":{"minecraft:sharpness":255}}}}`);
    await wait(1000);
    await expect('picked up item is clamped', 'Inventory[0]', 'sharpness', 5);
  });
  await t.test('custom limit', async () => {
    await clear();
    await t.rcon('minecraft:give Alpha diamond_sword[enchantments={"minecraft:looting":200}]');
    await expect('limit added by the server survived the config update', 'Inventory[0]', 'looting', 2);
  });
  await t.test('legal', async () => {
    await clear();
    await t.rcon('minecraft:give Alpha diamond_sword[enchantments={"minecraft:sharpness":3,"minecraft:unbreaking":9}]');
    await expect('level under the cap is untouched', 'Inventory[0]', 'sharpness', 3);
    await expect('unlisted enchant is untouched', 'Inventory[0]', 'unbreaking', 9);
  });
  await t.test('bypass', async () => {
    await clear();
    await t.rcon('op Alpha');
    await t.rcon(`minecraft:give Alpha ${SHARP}`);
    await expect('op keeps bypass', 'Inventory[0]', 'sharpness', 255);
    await t.rcon('deop Alpha');
    await t.rcon('celestcombat reload');
    await expect('reload rescans online players', 'Inventory[0]', 'sharpness', 5);
  });
};
