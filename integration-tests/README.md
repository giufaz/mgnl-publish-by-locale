# Integration tests

End-to-end tests of the module on a real Magnolia Community Edition: author and public in one Tomcat, in Docker, on a fresh repository, with the module and the demo installed. The scenarios are [Karate](https://github.com/karatelabs/karate) features.

```bash
integration-tests/run.sh                         # build, fresh Magnolia, every feature, stop and clean up
integration-tests/run.sh --keep                  # the same, and leave Magnolia running on http://localhost:8064 (superuser / superuser)
integration-tests/run.sh --reuse --tags=@smoke   # run features again on the Magnolia left running
integration-tests/run.sh --reuse --rebuild       # the same after a change of the code: new jars, restart, same data
integration-tests/run.sh --stop                  # stop the Magnolia left running and remove its data
```

Needs Docker only: Maven runs in Docker when it is not installed. One Magnolia at a time on a machine.

| Path | Content |
|---|---|
| `run.sh` | The whole run; options and environment variables in its header |
| `env/` | Docker Compose, the Magnolia image (the webapp comes from Magnolia's public Nexus), the container's start script, the Karate image, Maven in Docker |
| `features/` | The scenarios. `lib.groovy` is the library of calls the scenarios run inside Magnolia through the demo's test driver (`driver.feature`); `ui/admincentral.js` holds the steps in the AdminCentral; `config/` the app definitions the config scenarios write at runtime |
| `warmup/` | Opens the AdminCentral once before the scenarios: a Magnolia that has just started is slow |
| `reports/` | Karate's report of each run (`latest` = the last one); not in git |
