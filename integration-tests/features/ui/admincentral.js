// AdminCentral (Vaadin) steps for the UI features: the features call them, so they read as what an editor does.
// Elements are found by their visible text; the browser is Karate's driver (headless Chromium of the Karate image).
function fn() {
  var d = function () { return karate.driver; };
  var str = function (s) { return JSON.stringify(s); };
  // The first visible element matching css whose text contains text (JavaScript run in the page)
  var visible = function (css, text) {
    return 'Array.from(document.querySelectorAll(' + str(css) + ')).find(function (e) {'
        + ' return e.offsetParent !== null && e.innerText.indexOf(' + str(text) + ') >= 0; })';
  };
  // A real mouse click on that element: Vaadin widgets ignore a scripted element.click(). The element is marked to get
  // a selector of its own
  var clickVisible = function (css, text) {
    d().waitUntil('!!' + visible(css, text));
    d().script('(function () { document.querySelectorAll("[data-pbl-it-click]").forEach(function (e) {'
        + ' e.removeAttribute("data-pbl-it-click"); }); ' + visible(css, text) + '.setAttribute("data-pbl-it-click", "1"); })()');
    d().mouse('[data-pbl-it-click]').click();
  };
  // The row on screen whose text contains name (JavaScript expression)
  var rowOf = function (name) {
    return "Array.from(document.querySelectorAll('tr.v-treegrid-row, tr.v-grid-row')).find(function (r) {"
        + " return r.offsetParent !== null && !!r.querySelector('td') && r.innerText.indexOf(" + str(name) + ") >= 0; })";
  };
  var ui = {};

  ui.login = function () {
    d().setUrl(author + '/.magnolia/admincentral');
    d().waitFor('input[name=mgnlUserPSWD]');
    d().input('input[name=mgnlUserId]', mgnlUser);
    d().input('input[name=mgnlUserPSWD]', mgnlPassword);
    d().script("document.querySelector('input[name=mgnlUserPSWD]').form.submit()");
    d().waitFor('.v-app');
    // The first superuser login on a fresh instance shows the notice about usage statistics, which blocks the apps
    karate.pause(3000);
    if (d().script('!!' + visible('body *', 'Help make Magnolia better'))) {
      clickVisible('.v-button', 'OK');
      d().waitUntil('!' + visible('body *', 'Help make Magnolia better'));
    }
  };

  // For warmup/warmup.feature: logs in and opens an app, again and again until it works or the seconds are over
  ui.warmUp = function (seconds) {
    var deadline = java.lang.System.currentTimeMillis() + seconds * 1000;
    var attempt = 0;
    while (true) {
      attempt++;
      try {
        ui.login();
        d().script('window.location.hash = ' + str('app:items:browser;/:treeview:'));
        d().waitUntil("!!document.querySelector('.v-actionbar')");
        karate.log('AdminCentral is warm (attempt ' + attempt + ')');
        return;
      } catch (e) {
        karate.log('AdminCentral is still warming up (attempt ' + attempt + '): ' + e);
        if (java.lang.System.currentTimeMillis() > deadline) {
          karate.fail('the AdminCentral did not open an app within ' + seconds + ' seconds');
        }
        d().clearCookies(); // a new attempt starts from the login form
      }
    }
  };

  // --- Browser of an app ---

  // Opens the browser of app at path through the URL fragment; the tree expands to the node and selects it
  ui.openBrowser = function (app, path) {
    d().script('window.location.hash = ' + str('app:' + app + ':browser;' + path + ':treeview:'));
    d().waitUntil("!!document.querySelector('.v-actionbar') && document.querySelectorAll('tr.v-treegrid-row').length > 0");
    var depth = path.split('/').length - 2; // '/a' = 0, '/a/b' = 1
    d().waitUntil("!!document.querySelector('tr.v-treegrid-row-selected.v-treegrid-row-depth-" + depth + "')");
    karate.pause(1500); // the action bar follows the selection
  };
  // Closes the app on screen (the cross of its tab): the app opened next is built from the app definition of that moment
  ui.closeApp = function () {
    var hash = d().script('window.location.hash');
    clickVisible('.v-tabsheet-caption-close', '');
    d().waitUntil('window.location.hash != ' + str(hash));
    karate.pause(1000);
  };
  // Magnolia's status of the selected row in its status column: 'published', 'modified', 'draft'
  ui.selectedRowStatus = function () {
    return d().script("(function () { var e = document.querySelector('tr.v-treegrid-row-selected .activation-status');"
        + " var m = e ? /color-status-([a-z-]+)/.exec(e.className) : null; return m ? m[1] : ''; })()");
  };
  // Visible buttons of the action bar, in order, with " (disabled)" when greyed out
  ui.actions = function () {
    return d().script("Array.from(document.querySelectorAll('.v-actionbar .v-action'))"
        + ".filter(function (e) { return e.offsetParent !== null; })"
        + ".map(function (e) { return e.innerText.trim() + (e.classList.contains('v-disabled') ? ' (disabled)' : ''); })");
  };
  // The buttons of the action bar that are the module's
  ui.byLocaleActions = function () {
    return ui.actions().filter(function (a) { return a.indexOf('by locale') >= 0; });
  };
  ui.clickAction = function (label) {
    clickVisible('.v-actionbar .v-action', label);
    d().waitFor('.v-window');
    karate.pause(1500);
  };

  // --- The detail form of a content app: Magnolia's React front end ("Warp") in an iframe ---

  // Runs fn inside the Warp iframe on screen, then goes back to the page. The AdminCentral keeps the tabs of the
  // session open, each with its own iframe, and Karate's frame indexes are not in the page's order: the frame is found
  // by the identifier of the item in the URL of the iframe on screen
  var inWarpFrame = function (fn) {
    var onScreen = "Array.from(document.querySelectorAll('iframe')).find(function (e) {"
        + " return e.offsetParent !== null && e.src.indexOf('warp-frontend') >= 0; })";
    d().waitUntil('!!' + onScreen);
    var id = d().script('(' + onScreen + '.src.match(/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/) || [""])[0]');
    for (var attempt = 0; attempt < 20; attempt++) {
      for (var i = 0; i < 8; i++) {
        var found = false;
        try {
          d().switchFrame(i);
          found = d().script("location.href.indexOf('warp-frontend') >= 0 && location.href.indexOf(" + str(id) + ") >= 0"
              + " && document.querySelectorAll('button').length > 0");
        } catch (e) {
          found = false;
        }
        if (found) {
          try {
            return fn();
          } finally {
            d().switchFrame(null);
          }
        }
        try { d().switchFrame(null); } catch (e) { /* no such frame: already on the page */ }
      }
      karate.pause(500);
    }
    karate.fail('no Warp form on screen');
  };
  // Opens the detail form of the item at path, as an editor does: selects it in the browser, clicks "Edit item"
  ui.openDetail = function (app, path) {
    ui.openBrowser(app, path);
    clickVisible('.v-actionbar .v-action', 'Edit item');
    inWarpFrame(function () { d().waitUntil("document.querySelectorAll('input').length > 1"); });
    karate.pause(1500);
  };

  // The language of the form (the select in its footer): its code, e.g. 'fr'
  ui.formLanguage = function (code) {
    inWarpFrame(function () {
      d().select('.mgnl-form__footer select', code);
    });
    karate.pause(3000); // the form loads the values of that language
  };
  ui.formLanguageShown = function () {
    return inWarpFrame(function () { return d().script("document.querySelector('.mgnl-form__footer select').value"); });
  };
  // Value of the field with this id (the property name, without the language)
  ui.formValue = function (field) {
    return inWarpFrame(function () { return d().script('document.getElementById(' + str(field) + ').value'); });
  };
  // Replaces the value of a text field, typing as an editor does; '' = select everything and press Backspace
  ui.formType = function (field, value) {
    inWarpFrame(function () {
      d().script('(function () { var e = document.getElementById(' + str(field) + '); e.focus(); e.select(); })()');
      d().input("[id='" + field + "']", value === '' ? '\uE003' : value);
      d().script('document.getElementById(' + str(field) + ').blur()');
    });
    karate.pause(500);
  };
  ui.formSave = function () {
    inWarpFrame(function () { d().script("document.querySelector('.mgnl-form__footer button[type=submit]').click()"); });
    karate.pause(4000); // the save runs on the server
  };

  // --- The column "Language status" ---

  ui.columnHeaders = function () {
    return d().script("Array.from(document.querySelectorAll('th.v-treegrid-cell, th.v-grid-cell'))"
        + ".filter(function (e) { return e.offsetParent !== null; })"
        + ".map(function (e) { return e.innerText.trim(); }).filter(function (t) { return t.length > 0; })");
  };
  ui.waitForRow = function (name) { d().waitUntil('!!' + rowOf(name)); karate.pause(1000); };
  // The marks of the row, in order: 'fr:modified:modified' = code, the module's state, the colour of Magnolia's status
  // ('published', 'modified', 'draft'); [] for an empty cell
  ui.rowMarks = function (name) {
    return d().script("(function () { var row = " + rowOf(name) + ";"
        + " return Array.from(row.querySelectorAll('.pbl-mark')).map(function (m) {"
        + " return m.innerText.trim() + ':' + (/pbl-(published|modified|notPublished)/.exec(m.className) || [])[1]"
        + " + ':' + (/color-status-([a-z-]+)/.exec(m.className) || [])[1]; }); })()");
  };
  // Heights of the rows on screen, without doubles: one value when the marks leave every row as high as Magnolia makes it
  ui.rowHeights = function () {
    return d().script("Array.from(new Set(Array.from(document.querySelectorAll('tr.v-treegrid-row, tr.v-grid-row'))"
        + ".filter(function (r) { return r.offsetParent !== null && !!r.querySelector('td'); })"
        + ".map(function (r) { return Math.round(r.getBoundingClientRect().height); })))");
  };
  // The lines of the tooltip of a cell (column = its caption), as an editor gets it with the mouse on the cell; [] if none
  ui.cellTooltip = function (name, column) {
    var point = d().script("(function () { var heads = Array.from(document.querySelectorAll('th.v-treegrid-cell, th.v-grid-cell'))"
        + ".filter(function (e) { return e.offsetParent !== null; });"
        + " var index = heads.findIndex(function (e) { return e.innerText.trim() == " + str(column) + "; });"
        + " var x = " + rowOf(name) + ".querySelectorAll('td')[index].getBoundingClientRect();"
        + " return { x: Math.round(x.left + x.width / 2), y: Math.round(x.top + x.height / 2) }; })()");
    // away first: a tooltip on screen belongs to the cell the mouse was on
    d().mouse().move(5, 5);
    karate.pause(1500);
    d().mouse().move(point.x - 20, point.y);
    d().mouse().move(point.x, point.y);
    karate.pause(2500);
    return d().script("Array.from(document.querySelectorAll('.v-tooltip')).filter(function (t) { return t.getBoundingClientRect().left > 0; })"
        + ".map(function (t) { return Array.from(t.querySelectorAll('.v-tooltip-text > div')).map(function (l) { return l.innerText.trim(); }); })"
        + ".reduce(function (a, b) { return a.concat(b); }, [])");
  };

  // --- The module's dialogs ---

  // Checkboxes of the open dialog: "<caption> [x]" checked, "[ ]" not, " disabled" when it can't be changed
  ui.dialogCheckboxes = function () {
    d().waitFor('.v-window .v-checkbox');
    return d().script("Array.from(document.querySelectorAll('.v-window .v-checkbox')).map(function (e) {"
        + " var input = e.querySelector('input');"
        + " return e.innerText.trim() + ' [' + (input.checked ? 'x' : ' ') + ']' + (input.disabled ? ' disabled' : ''); })");
  };
  ui.dialogCheckboxCount = function () {
    d().waitFor('.v-window .pbl-locales');
    return d().script("document.querySelectorAll('.v-window .v-checkbox').length");
  };
  // Buttons of the dialog's footer, in order, with " (disabled)" when greyed out
  ui.dialogButtons = function () {
    return d().script("Array.from(document.querySelectorAll('.v-window .v-button.action-control'))"
        + ".filter(function (e) { return e.offsetParent !== null; })"
        + ".map(function (e) { return e.innerText.trim() + (e.classList.contains('v-disabled') ? ' (disabled)' : ''); })");
  };
  // Ticks or unticks the locale whose caption starts with label, e.g. "French (fr)"
  ui.check = function (label) {
    clickVisible('.v-window .v-checkbox label', label);
    karate.pause(1500);
  };
  // The texts next to the checkboxes ('' when none): only the fixed information of the dialog may be there
  ui.dialogTextUnderLanguages = function () {
    d().waitFor('.v-window .pbl-locales');
    return d().script("(function () { var g = document.querySelector('.v-window .pbl-locales'); var box = g.closest('.v-verticallayout');"
        + " return Array.from(box.children).filter(function (c) { return !c.contains(g); })"
        + ".map(function (c) { return c.innerText.trim(); }).filter(function (t) { return t.length > 0; }).join(' | '); })()");
  };
  // The fixed information of the dialog ('' when none), and whether it is a warning
  ui.dialogInfo = function () {
    return d().script("(function () { var e = document.querySelector('.v-window .pbl-info'); return e ? e.innerText.trim() : ''; })()");
  };
  ui.dialogInfoIsWarning = function () {
    return d().script("!!document.querySelector('.v-window .pbl-info.pbl-warning .icon-warning')");
  };
  // The comment for the approver: only where the app publishes through the approval workflow
  ui.dialogCommentShown = function () {
    return d().script("(function () { var e = document.querySelector('.v-window textarea.pbl-comment'); return !!e && e.offsetParent !== null; })()");
  };
  ui.clickDialogButton = function (label) {
    clickVisible('.v-window .v-button', label);
    karate.pause(3000); // the publication runs on the server
  };
  ui.dialogOpen = function () { return d().script("!!document.querySelector('.v-window')"); };
  ui.waitForDialogClosed = function () { d().waitUntil("!document.querySelector('.v-window')"); };

  // --- Magnolia's dialogs (page properties) ---

  ui.dialogText = function () {
    d().waitFor('.v-window');
    return d().script("document.querySelector('.v-window').innerText.replace(/\\s+/g, ' ').trim()");
  };
  // Values of the text fields of the open dialog, in order
  ui.dialogValues = function () {
    d().waitFor('.v-window input[type=text]');
    return d().script("Array.from(document.querySelectorAll('.v-window input[type=text]')).map(function (e) { return e.value; })");
  };
  // Types value in the n-th text field (from 0) in place of its value, as an editor does; '' = select all and Backspace
  ui.dialogType = function (index, value) {
    d().script("(function () { document.querySelectorAll('[data-pbl-it-input]').forEach(function (e) { e.removeAttribute('data-pbl-it-input'); });"
        + " var e = document.querySelectorAll('.v-window input[type=text]')[" + index + "]; e.setAttribute('data-pbl-it-input', '1'); e.focus(); e.select(); })()");
    d().input('[data-pbl-it-input]', value === '' ? '\uE003' : value);
    d().script("document.querySelector('[data-pbl-it-input]').blur()");
    karate.pause(500);
  };
  // Picks the option with this text in the n-th drop-down (from 0) of the open dialog
  ui.dialogSelect = function (index, option) {
    d().script("(function () { document.querySelectorAll('[data-pbl-it-select]').forEach(function (e) { e.removeAttribute('data-pbl-it-select'); });"
        + " document.querySelectorAll('.v-window .v-filterselect .v-filterselect-button')[" + index + "].setAttribute('data-pbl-it-select', '1'); })()");
    d().mouse('[data-pbl-it-select]').click();
    d().waitUntil("!!document.querySelector('.v-filterselect-suggestpopup .gwt-MenuItem')");
    clickVisible('.v-filterselect-suggestpopup .gwt-MenuItem', option);
    karate.pause(1500);
  };

  // --- Notifications, screenshots ---

  // Texts of the notifications on screen (position: fixed, so no offsetParent test)
  ui.notifications = function () {
    return d().script("Array.from(document.querySelectorAll('.v-Notification')).map(function (e) { return e.innerText.trim().replace(/\\s+/g, ' '); })");
  };
  ui.waitForNotification = function (text) {
    d().waitUntil("Array.from(document.querySelectorAll('.v-Notification')).some(function (e) { return e.innerText.indexOf(" + str(text) + ") >= 0; })");
  };
  // A screenshot in the Karate report, as evidence of what the step saw
  ui.screenshot = function () { d().screenshot(true); };

  return ui;
}
