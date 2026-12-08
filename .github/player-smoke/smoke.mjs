import mineflayer from "mineflayer";

const phase = process.argv[2];
const host = "127.0.0.1";
const port = 25565;
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function waitUntil(predicate, description, timeoutMs = 12000) {
  const started = Date.now();
  while (Date.now() - started < timeoutMs) {
    if (predicate()) return;
    await sleep(100);
  }
  throw new Error("Timed out waiting for: " + description);
}

function connect(username) {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host, port, username });
    const timeout = setTimeout(() => reject(new Error(username + " did not spawn")), 20000);
    bot.once("spawn", () => {
      clearTimeout(timeout);
      resolve(bot);
    });
    bot.once("error", reject);
  });
}

function count(bot, itemName) {
  return bot.inventory.items()
    .filter((item) => item.name === itemName)
    .reduce((total, item) => total + item.count, 0);
}

function slot(bot, index) {
  return bot.inventory.slots[index] ?? null;
}

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

async function prepareCrashRecovery() {
  const bot = await connect("StaffProbe");
  try {
    bot.chat("/give @s minecraft:diamond 7");
    bot.chat("/give @s minecraft:iron_ingot 11");
    bot.chat("/item replace entity @s armor.head with minecraft:diamond_helmet");
    bot.chat("/item replace entity @s armor.chest with minecraft:diamond_chestplate");
    bot.chat("/item replace entity @s armor.legs with minecraft:diamond_leggings");
    bot.chat("/item replace entity @s armor.feet with minecraft:diamond_boots");
    bot.chat("/item replace entity @s weapon.offhand with minecraft:shield");

    await waitUntil(() =>
      count(bot, "diamond") === 7 &&
      count(bot, "iron_ingot") === 11 &&
      slot(bot, 5)?.name === "diamond_helmet" &&
      slot(bot, 6)?.name === "diamond_chestplate" &&
      slot(bot, 7)?.name === "diamond_leggings" &&
      slot(bot, 8)?.name === "diamond_boots" &&
      slot(bot, 45)?.name === "shield",
    "seeded main inventory, armor and offhand");

    bot.chat("/admin staffmode");
    await waitUntil(() =>
      count(bot, "diamond") === 0 &&
      count(bot, "iron_ingot") === 0 &&
      !slot(bot, 5) && !slot(bot, 6) && !slot(bot, 7) && !slot(bot, 8) && !slot(bot, 45),
    "staff mode to replace the player's inventory");

    await sleep(1200);
    const pid = Number(process.env.PAPER_PID);
    assert(Number.isInteger(pid) && pid > 0, "PAPER_PID is required for the crash-recovery simulation");
    process.kill(pid, "SIGKILL");
    await sleep(800);
  } finally {
    try { bot._client.end(); } catch {}
  }
}

async function verifyRecoveryAndPlayerWorkflows() {
  const staff = await connect("StaffProbe");
  const target = await connect("TargetProbe");
  const staffMessages = [];
  const targetMessages = [];
  staff.on("messagestr", (message) => staffMessages.push(message));
  target.on("messagestr", (message) => targetMessages.push(message));

  try {
    await waitUntil(() =>
      count(staff, "diamond") === 7 &&
      count(staff, "iron_ingot") === 11 &&
      slot(staff, 5)?.name === "diamond_helmet" &&
      slot(staff, 6)?.name === "diamond_chestplate" &&
      slot(staff, 7)?.name === "diamond_leggings" &&
      slot(staff, 8)?.name === "diamond_boots" &&
      slot(staff, 45)?.name === "shield",
    "crash recovery of main inventory, armor and offhand", 20000);

    staff.chat("/admin");
    await waitUntil(() => staff.currentWindow !== null, "opening the SourceAdmin GUI");
    staff.closeWindow(staff.currentWindow);

    target.chat("/helpop preproduction integration request");
    target.chat("/suggest preproduction integration suggestion");
    staff.chat("/report TargetProbe preproduction integration report");
    await waitUntil(() =>
      targetMessages.some((m) => /help|ayuda|solicitud|ticket/i.test(m)) ||
      staffMessages.some((m) => /report|reporte/i.test(m)),
    "community command feedback", 10000);

    const muteFeedbackStart = staffMessages.length;
    staff.chat("/mute TargetProbe preproduction-test");
    await waitUntil(() => staffMessages.slice(muteFeedbackStart).some((m) => /mutead|muted/i.test(m)),
      "SourceAdmin global mute confirmation", 10000);
    const staffBeforeMutedMessage = staffMessages.length;
    const targetBeforeMutedMessage = targetMessages.length;
    target.chat("/msg StaffProbe SHOULD_NOT_DELIVER_GLOBAL_MUTE");
    target.chat("SHOULD_NOT_DELIVER_GLOBAL_MUTE_PUBLIC_CHAT");
    target.chat("/mail send StaffProbe blocked|SHOULD_NOT_DELIVER_GLOBAL_MUTE_MAIL");
    target.chat("/conv StaffProbe");
    staff.chat("/mailprobe TargetProbe StaffProbe SHOULD_NOT_DELIVER_GLOBAL_MUTE_API");
    await waitUntil(() => staffMessages.slice(staffBeforeMutedMessage).some((m) => m.includes("SOURCE_MAIL_PROBE:false")),
      "SourceAdmin global mute marker must reject direct SourceMail API sends", 10000);
    await waitUntil(() => targetMessages.slice(targetBeforeMutedMessage).some((m) => /sanción global|global mute/i.test(m)),
      "SourceChat must reject private-message and mail sends through the global-mute marker", 10000);
    await waitUntil(() => targetMessages.slice(targetBeforeMutedMessage).some((m) => /mutead|muted/i.test(m)),
      "SourceAdmin command guard must still block the configured /conv command", 10000);
    await sleep(1200);
    assert(!staffMessages.slice(staffBeforeMutedMessage).some((m) =>
      m.includes("SHOULD_NOT_DELIVER_GLOBAL_MUTE") || /correo enviado|mail sent/i.test(m)),
      "Global mute must block SourceChat private messages, public chat and mail without storing or delivering them");

    const unmuteFeedbackStart = staffMessages.length;
    staff.chat("/unmute TargetProbe preproduction-test");
    await waitUntil(() => staffMessages.slice(unmuteFeedbackStart).some((m) => /desmutead|unmuted/i.test(m)),
      "SourceAdmin global unmute confirmation", 10000);
    staff.chat("/mailprobe TargetProbe StaffProbe SOURCEADMIN_MUTE_REMOVED_MAIL_API");
    await waitUntil(() => staffMessages.some((m) => m.includes("SOURCE_MAIL_PROBE:true")),
      "SourceMail API resumes after SourceAdmin unmute removes the marker", 10000);

    const tempMuteFeedbackStart = staffMessages.length;
    staff.chat("/tempmute TargetProbe 2s expiry-probe");
    await waitUntil(() => staffMessages.slice(tempMuteFeedbackStart).some((m) => /mutead|muted/i.test(m)),
      "SourceAdmin temporary mute confirmation", 10000);
    await sleep(4000);
    const expiredMuteApiStart = staffMessages.length;
    staff.chat("/mailprobe TargetProbe StaffProbe TEMP_MUTE_EXPIRED_API_DELIVERED");
    await waitUntil(() => staffMessages.slice(expiredMuteApiStart).some((m) => m.includes("SOURCE_MAIL_PROBE:true")),
      "temporary mute expiry must automatically remove the SourceChat global-mute marker without a player command", 10000);

    const localMuteFeedbackStart = staffMessages.length;
    staff.chat("/chatmute TargetProbe");
    await waitUntil(() => staffMessages.slice(localMuteFeedbackStart).some((m) => /silenci|mute|muted/i.test(m)),
      "SourceChat local mute confirmation", 10000);
    const staffBeforeLocalMute = staffMessages.length;
    target.chat("SHOULD_NOT_DELIVER_SOURCECHAT_LOCAL_MUTE");
    await sleep(1200);
    assert(!staffMessages.slice(staffBeforeLocalMute).some((m) => m.includes("SHOULD_NOT_DELIVER_SOURCECHAT_LOCAL_MUTE")),
      "SourceChat local chat mute must remain separate and effective");

    staff.chat("/staffchat");
    await sleep(300);
    const staffBeforeStaffChat = staffMessages.length;
    staff.chat("SOURCEADMIN_STAFF_CHAT_PROBE");
    await sleep(700);
    assert(staffMessages.slice(staffBeforeStaffChat).some((m) => m.includes("SOURCEADMIN_STAFF_CHAT_PROBE")),
      "SourceAdmin staff chat must accept staff messages");
    assert(!targetMessages.some((m) => m.includes("SOURCEADMIN_STAFF_CHAT_PROBE")),
      "SourceAdmin staff chat must not leak to ordinary players");

    console.log("PLAYER_SMOKE_OK: crash recovery, armor/offhand, GUI, HelpOP, reports, suggestions, global mute, SourceChat local mute and private staff chat");
  } finally {
    try { staff.quit(); } catch {}
    try { target.quit(); } catch {}
  }
}

if (phase === "--prepare") {
  await prepareCrashRecovery();
} else if (phase === "--recover") {
  await verifyRecoveryAndPlayerWorkflows();
} else {
  throw new Error("Usage: node smoke.mjs --prepare|--recover");
}
