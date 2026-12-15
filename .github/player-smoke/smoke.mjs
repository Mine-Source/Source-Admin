import mineflayer from "mineflayer";

const phase = process.argv[2];
const host = "127.0.0.1";
const port = Number(process.env.SMOKE_PORT || 25565);
if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error("SMOKE_PORT must be a valid TCP port");
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function waitUntil(predicate, description, timeoutMs = 12000) {
  const started = Date.now();
  while (Date.now() - started < timeoutMs) {
    if (predicate()) return;
    await sleep(100);
  }
  throw new Error("Timed out waiting for: " + description);
}

async function waitForModuleIcon(bot, expected, description) {
  const started = Date.now();
  while (Date.now() - started < 20000) {
    if (bot.currentWindow?.slots[6]?.name === expected) return;
    await sleep(100);
  }
  const window = bot.currentWindow;
  const visible = window?.slots.slice(0, 18).map((item, index) => item ? `${index}:${item.name}` : `${index}:empty`).join(", ") ?? "no open window";
  console.log(`MODULE_GUI_DIAGNOSTIC ${description}: window=${window?.id ?? "none"} slots=${visible}`);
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

async function verifyStandaloneAdministration() {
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

    target.chat("/helpop standalone integration request");
    target.chat("/suggest standalone integration suggestion");
    staff.chat("/report TargetProbe standalone integration report");
    await waitUntil(() =>
      targetMessages.some((m) => /help|ayuda|solicitud|ticket/i.test(m)) ||
      staffMessages.some((m) => /report|reporte/i.test(m)),
    "community command feedback", 10000);

    staff.chat("/staffchat");
    await sleep(300);
    const staffBefore = staffMessages.length;
    staff.chat("SOURCEADMIN_STAFF_CHAT_PROBE");
    await sleep(700);
    assert(staffMessages.slice(staffBefore).some((m) => m.includes("SOURCEADMIN_STAFF_CHAT_PROBE")),
      "SourceAdmin staff chat must accept staff messages");
    assert(!targetMessages.some((m) => m.includes("SOURCEADMIN_STAFF_CHAT_PROBE")),
      "SourceAdmin staff chat must not leak to ordinary players");

    console.log("PLAYER_SMOKE_OK: standalone startup, API, GUI, staff mode crash recovery, reports, HelpOP, suggestions and private staff chat");
  } finally {
    try { staff.quit(); } catch {}
    try { target.quit(); } catch {}
  }
}

async function runProviderProbe() {
  const staff = await connect("StaffProbe");
  const target = await connect("TargetProbe");
  const messages = [];
  staff.on("messagestr", (message) => messages.push(message));
  try {
    staff.chat("/providerprobe");
    await waitUntil(() => messages.some((message) => message.includes("PROVIDER_BACKEND_PROBE_OK")),
      "official punishment provider backend integration probe", 90000);
    console.log("PROVIDER_PLAYER_SMOKE_OK: online staff and target clients remained connected through provider test");
  } finally {
    try { staff.quit(); } catch {}
    try { target.quit(); } catch {}
  }
}

async function clickMenuAndWait(bot, slotIndex, description) {
  const previous = bot.currentWindow;
  await bot.clickWindow(slotIndex, 0, 0);
  await waitUntil(() => bot.currentWindow !== null && bot.currentWindow !== previous,
    description, 12000);
  await sleep(250);
}

async function exerciseGuiNavigation(staff) {
  staff.chat("/admin");
  await waitUntil(() => staff.currentWindow !== null, "opening the main SourceAdmin GUI");
  assert(staff.currentWindow.slots.length >= 45, "main GUI must have its expected inventory");

  await clickMenuAndWait(staff, 24, "opening Diagnostics from the main GUI");
  assert(staff.currentWindow.slots.length >= 54, "Diagnostics must render its paginated inventory");
  await clickMenuAndWait(staff, 48, "returning from Diagnostics");

  await clickMenuAndWait(staff, 14, "opening the Report Center");
  await clickMenuAndWait(staff, 48, "returning from the Report Center");
  await clickMenuAndWait(staff, 15, "opening the HelpOP queue");
  await clickMenuAndWait(staff, 48, "returning from the HelpOP queue");
  await clickMenuAndWait(staff, 16, "opening the Suggestions queue");
  await clickMenuAndWait(staff, 48, "returning from the Suggestions queue");

  await clickMenuAndWait(staff, 19, "opening the world selector");
  assert(staff.currentWindow.slots[0], "world selector must display at least one loaded world");
  await clickMenuAndWait(staff, 0, "opening the selected world's controls");
  await clickMenuAndWait(staff, 13, "opening the selected world's game-rule browser");
  assert(staff.currentWindow.slots.length >= 54, "game-rule browser must render its registry entries");
  await clickMenuAndWait(staff, 48, "returning from the game-rule browser");
  await clickMenuAndWait(staff, 31, "returning from world controls");
  await clickMenuAndWait(staff, 48, "returning from the world selector");

  await clickMenuAndWait(staff, 20, "opening the server controls");
  await clickMenuAndWait(staff, 10, "opening worlds from server controls");
  await clickMenuAndWait(staff, 48, "returning to server controls");
  await clickMenuAndWait(staff, 40, "returning to the main GUI");

  await clickMenuAndWait(staff, 40, "opening the module manager");
  const suggestionsBefore = staff.currentWindow.slots[6];
  assert(suggestionsBefore?.name === "lime_dye", "Suggestions module must start enabled in the smoke fixture");
  await clickMenuAndWait(staff, 6, "opening the Suggestions module toggle");
  await staff.clickWindow(11, 0, 0);
  await waitUntil(() => staff.currentWindow?.slots[11]?.name === "lime_concrete",
    "arming the first module-toggle confirmation");
  await sleep(1000);
  console.log("MODULE_GUI_ACTION: confirming Suggestions disable");
  await staff.clickWindow(11, 0, 0);
  await waitForModuleIcon(staff, "gray_dye", "confirming Suggestions module disable");
  assert(staff.currentWindow.slots[6]?.name === "gray_dye",
    "Suggestions module must show disabled after the confirmed live toggle");
  // A new confirmation starts UNARMED: orange concrete arms it, then lime
  // concrete is the separate final-confirm action. Do not mistake the second
  // stage's initial button for the already-armed state.
  await sleep(250);
  await staff.clickWindow(6, 0, 0);
  await waitUntil(() => staff.currentWindow?.slots[11]?.name === "orange_concrete",
    "opening the disabled Suggestions module confirmation");
  await sleep(250);
  await staff.clickWindow(11, 0, 0);
  await waitUntil(() => staff.currentWindow?.slots[11]?.name === "lime_concrete",
    "arming the second module-toggle confirmation");
  await sleep(1000);
  console.log("MODULE_GUI_ACTION: confirming Suggestions re-enable");
  await staff.clickWindow(11, 0, 0);
  await waitForModuleIcon(staff, "lime_dye", "confirming Suggestions module re-enable");
  assert(staff.currentWindow.slots[6]?.name === "lime_dye",
    "Suggestions module must return to enabled after the confirmed live toggle");
  console.log("PAPER_MODULE_LIFECYCLE_OK: Suggestions disabled and re-enabled through double-confirmation GUI");
  // The final-confirm click is still inside the GUI's 150 ms rate-limit window.
  // Wait before navigating back; otherwise the legitimate click is discarded.
  await sleep(300);
  await clickMenuAndWait(staff, 48, "returning from the module manager");
  staff.closeWindow(staff.currentWindow);
  console.log("PAPER_GUI_NAVIGATION_OK: diagnostics, reports, HelpOP, suggestions, world controls, game rules, server controls and module lifecycle");
}

async function runSoak() {
  const bots = await Promise.all(["StaffProbe", "SoakUserA", "SoakUserB", "SoakUserC"].map(connect));
  const [staff, userA, userB, userC] = bots;
  const unexpectedDisconnects = [];
  for (const bot of bots) {
    bot.on("end", () => unexpectedDisconnects.push(bot.username));
    bot.on("kicked", (reason) => unexpectedDisconnects.push(bot.username + " kicked: " + String(reason)));
  }
  try {
    await exerciseGuiNavigation(staff);
    const started = Date.now();
    const duration = Number(process.env.SOAK_DURATION_MS || 900000);
    let cycle = 0;
    while (Date.now() - started < duration) {
      cycle++;
      userA.chat("/helpop SourceAdmin soak cycle " + cycle);
      userB.chat("/suggest SourceAdmin soak cycle " + cycle);
      staff.chat("/report SoakUserA SourceAdmin soak cycle " + cycle);
      if (cycle % 4 === 0) {
        staff.chat("/admin");
        await sleep(250);
        if (staff.currentWindow) staff.closeWindow(staff.currentWindow);
      }
      await sleep(30000);
      if (unexpectedDisconnects.length) {
        throw new Error("Soak clients disconnected unexpectedly: " + unexpectedDisconnects.join(", "));
      }
    }
    console.log("PAPER_SOAK_PLAYERS_OK: " + bots.length + " concurrent clients, " + cycle + " write cycles");
  } finally {
    for (const bot of bots) {
      try { bot.quit(); } catch {}
    }
  }
}

if (phase === "--prepare") {
  await prepareCrashRecovery();
} else if (phase === "--recover") {
  await verifyStandaloneAdministration();
} else if (phase === "--provider") {
  await runProviderProbe();
} else if (phase === "--soak") {
  await runSoak();
} else {
  throw new Error("Usage: node smoke.mjs --prepare|--recover|--provider|--soak");
}
