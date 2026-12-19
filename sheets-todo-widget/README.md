# Todo List widget for Google Sheets

A sidebar for Google Sheets that shows your todo list, which is stored in a sheet named **Todo**.

- Add tasks with an optional due date and priority (High, Medium or Low)
- Tick tasks off, delete them, or clear all completed tasks
- To do / Done / All tabs, a progress bar, and overdue dates shown in red
- Stays in sync with the sheet: edits you make in the sheet show up within 30 seconds

## Install (about 2 minutes)

1. Open your Google Sheet (or create one at sheets.new).
2. Go to **Extensions → Apps Script**.
3. Replace everything in `Code.gs` with the contents of [`Code.gs`](Code.gs).
4. Click **+ → HTML**, name the file `Sidebar` (exactly), and paste in [`Sidebar.html`](Sidebar.html).
5. Click **Save**, go back to the sheet and reload the page.
6. Use the new **✅ Todo → Open todo list** menu. The first time, Google asks you to authorize the script.

The script creates the `Todo` sheet with these columns: ID (hidden), Done, Task, Due, Priority, Created.
You can also type tasks straight into the sheet; they get an ID the next time the sidebar loads.
