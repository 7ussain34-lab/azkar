/**
 * Todo List widget for Google Sheets.
 * Adds a "✅ Todo" menu that opens a sidebar showing the tasks stored
 * in the "Todo" sheet. Tasks can be added, ticked off and deleted from
 * the sidebar or edited directly in the sheet; both stay in sync.
 */

var SHEET_NAME = 'Todo';
var HEADERS = ['ID', 'Done', 'Task', 'Due', 'Priority', 'Created'];
var PRIORITIES = ['High', 'Medium', 'Low'];

function onOpen() {
  SpreadsheetApp.getUi()
    .createMenu('✅ Todo')
    .addItem('Open todo list', 'showTodoSidebar')
    .addItem('Set up Todo sheet', 'setupTodoSheet')
    .addToUi();
}

function showTodoSidebar() {
  getTodoSheet_();
  var html = HtmlService.createHtmlOutputFromFile('Sidebar').setTitle('My Todo List');
  SpreadsheetApp.getUi().showSidebar(html);
}

/** Creates (or repairs) the Todo sheet with headers, checkboxes and validation. */
function setupTodoSheet() {
  var sheet = getTodoSheet_();
  SpreadsheetApp.getActive().setActiveSheet(sheet);
  SpreadsheetApp.getActive().toast('Todo sheet is ready.', 'Todo', 3);
}

function getTodoSheet_() {
  var ss = SpreadsheetApp.getActive();
  var sheet = ss.getSheetByName(SHEET_NAME);
  if (!sheet) {
    sheet = ss.insertSheet(SHEET_NAME);
  }
  if (sheet.getRange(1, 1).getValue() !== HEADERS[0]) {
    sheet.getRange(1, 1, 1, HEADERS.length).setValues([HEADERS])
      .setFontWeight('bold').setBackground('#1a73e8').setFontColor('#ffffff');
    sheet.setFrozenRows(1);
    sheet.hideColumns(1);                 // ID column is internal
    sheet.setColumnWidth(3, 320);
    var maxRows = sheet.getMaxRows() - 1;
    sheet.getRange(2, 2, maxRows, 1).insertCheckboxes();
    sheet.getRange(2, 4, maxRows, 1).setNumberFormat('yyyy-mm-dd');
    sheet.getRange(2, 5, maxRows, 1).setDataValidation(
      SpreadsheetApp.newDataValidation().requireValueInList(PRIORITIES, true).build());
  }
  return sheet;
}

/** Returns all tasks for the sidebar. Rows typed directly into the sheet get an ID. */
function getTasks() {
  var sheet = getTodoSheet_();
  var last = sheet.getLastRow();
  if (last < 2) return [];
  var range = sheet.getRange(2, 1, last - 1, HEADERS.length);
  var rows = range.getValues();
  var tz = Session.getScriptTimeZone();
  var tasks = [];
  var idsChanged = false;

  rows.forEach(function (r) {
    if (!String(r[2]).trim()) return;     // skip empty rows
    if (!r[0]) { r[0] = Utilities.getUuid(); idsChanged = true; }
    tasks.push({
      id: r[0],
      done: r[1] === true,
      task: String(r[2]),
      due: r[3] instanceof Date ? Utilities.formatDate(r[3], tz, 'yyyy-MM-dd') : String(r[3] || ''),
      priority: PRIORITIES.indexOf(r[4]) >= 0 ? r[4] : 'Medium'
    });
  });

  if (idsChanged) {
    sheet.getRange(2, 1, rows.length, 1).setValues(rows.map(function (r) { return [r[0]]; }));
  }
  return tasks;
}

function addTask(text, due, priority) {
  text = String(text || '').trim();
  if (!text) throw new Error('Task cannot be empty.');
  return withLock_(function () {
    var sheet = getTodoSheet_();
    var row = findFirstEmptyRow_(sheet);
    if (row > sheet.getMaxRows()) sheet.insertRowsAfter(sheet.getMaxRows(), 50);
    sheet.getRange(row, 1, 1, HEADERS.length).setValues([[
      Utilities.getUuid(),
      false,
      text,
      due ? new Date(due + 'T00:00:00') : '',
      PRIORITIES.indexOf(priority) >= 0 ? priority : 'Medium',
      new Date()
    ]]);
    sheet.getRange(row, 2).insertCheckboxes();
    return getTasks();
  });
}

function toggleTask(id) {
  return withLock_(function () {
    var cell = findRowById_(id, 2);
    cell.setValue(cell.getValue() !== true);
    return getTasks();
  });
}

function deleteTask(id) {
  return withLock_(function () {
    var sheet = getTodoSheet_();
    sheet.deleteRow(findRowById_(id, 1).getRow());
    return getTasks();
  });
}

function clearCompleted() {
  return withLock_(function () {
    var sheet = getTodoSheet_();
    var last = sheet.getLastRow();
    if (last < 2) return [];
    var done = sheet.getRange(2, 2, last - 1, 1).getValues();
    for (var i = done.length - 1; i >= 0; i--) {   // bottom-up so indexes stay valid
      if (done[i][0] === true) sheet.deleteRow(i + 2);
    }
    return getTasks();
  });
}

function findRowById_(id, column) {
  var sheet = getTodoSheet_();
  var last = sheet.getLastRow();
  if (last >= 2) {
    var ids = sheet.getRange(2, 1, last - 1, 1).getValues();
    for (var i = 0; i < ids.length; i++) {
      if (ids[i][0] === id) return sheet.getRange(i + 2, column);
    }
  }
  throw new Error('Task not found. It may have been removed from the sheet.');
}

function findFirstEmptyRow_(sheet) {
  var last = sheet.getLastRow();
  if (last < 2) return 2;
  var tasks = sheet.getRange(2, 3, last - 1, 1).getValues();
  for (var i = 0; i < tasks.length; i++) {
    if (!String(tasks[i][0]).trim()) return i + 2;
  }
  return last + 1;
}

function withLock_(fn) {
  var lock = LockService.getDocumentLock();
  lock.waitLock(10000);
  try { return fn(); } finally { lock.releaseLock(); }
}
