function fn() {
  var base = karate.properties['mgnl.base'] || 'http://localhost:8064';
  var config = {
    author: base + '/magnoliaAuthor',
    publicInstance: base + '/magnoliaPublic',
    projectVersion: karate.properties['project.version'],
    lib: karate.readAsString('file:' + karate.properties['user.dir'] + '/lib.groovy'),
    // AdminCentral login of the UI features (the test instance's superuser)
    mgnlUser: karate.properties['mgnl.user'],
    mgnlPassword: karate.properties['mgnl.password']
  };
  karate.configure('headers', { Authorization: 'Basic ' + karate.properties['mgnl.authToken'] });
  // UI features: headless Chromium of the Karate image, started only by the features that use the driver
  karate.configure('driver', { type: 'chrome', headless: true, timeout: 30000 });
  // delivery(url, params, headers) -> { status, body, language }: anonymous GET (no Authorization header)
  config.delivery = function (url, params, headers) {
    return karate.call('file:' + karate.properties['user.dir'] + '/delivery-get.feature', { target: url, params: params, headers: headers }).result;
  };
  // mgnl('author' | 'public', "a call of lib.groovy") -> its result (JSON)
  config.mgnl = function (on, script) {
    return karate.call('file:' + karate.properties['user.dir'] + '/driver.feature', { on: on, script: script }).result;
  };
  // poll(function () { return <condition>; }, seconds): checks once a second; false when the time is over
  config.poll = function (condition, seconds) {
    for (var i = 0; i < (seconds || 60); i++) {
      if (condition()) return true;
      karate.pause(1000);
    }
    return false;
  };
  // lightFile(path, text) / lightDelete(path) on the author: a file or a folder under its light-modules folder
  config.lightFile = function (path, text) {
    var base64 = java.util.Base64.getEncoder().encodeToString(new java.lang.String(text).getBytes('UTF-8'));
    return mgnl('author', "lightWrite('" + path + "', '" + base64 + "')");
  };
  config.lightDelete = function (path) { return mgnl('author', "lightDelete('" + path + "')"); };
  // changeSiteLocales(off, add) on the author: the demo site without the locales off and with the locales added (plain
  // language codes), by a light-module decoration; changeSiteLocales([], []) = the demo's five again. Waits until the
  // module reads the new locales, returns them
  config.changeSiteLocales = function (off, add) {
    var path = 'pbl-it-locales/decorations/publish-by-locale-demo/sites/demo.yaml';
    var text = 'i18n:\n  locales:\n';
    off.forEach(function (code) { text += '    ' + code + ': {enabled: false}\n'; });
    add.forEach(function (code) { text += '    ' + code + ': {language: ' + code + ', enabled: true}\n'; });
    if (off.length + add.length == 0) lightDelete('pbl-it-locales'); else lightFile(path, text);
    var locales = null;
    for (var i = 0; i < 60; i++) {
      locales = mgnl('author', "siteLocales('pblitems', '/')");
      if (locales.length == 5 - off.length + add.length) return locales;
      karate.pause(1000);
    }
    karate.fail('the demo site did not get its new locales: ' + locales);
  };
  return config;
}
