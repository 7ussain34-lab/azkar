// Downloads the latest Azkar Band script and replaces this script with it.
const url = "https://raw.githubusercontent.com/7ussain34-lab/azkar/main/iphone/AzkarBand.js";
const code = await new Request(url).loadString();
const fm = module.filename.includes("Mobile Documents") ? FileManager.iCloud() : FileManager.local();
fm.writeString(module.filename, code);
const a = new Alert();
a.title = "Installed ✅";
a.message = "Close this script (X), open it again, and tap ▶.";
a.addAction("OK");
await a.present();
