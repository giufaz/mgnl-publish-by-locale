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
  return config;
}
