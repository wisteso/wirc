# wIRC

A modern IRC client in a single jar. Servers on the left, channels and direct messages next to them,
chat in the middle, users on the right. No installer: settings and logs live in `~/.wirc/`.

wIRC 2.0 is a complete rewrite and is under development. See [DESIGN.md](DESIGN.md).

## Running

Requires Java 25 or newer.

```
java -jar wirc.jar
```

or double-click `wirc.jar`.

## Building

```
mvn package
```

The runnable jar is written to `target/wirc.jar`.

## License

GPL-3.0. See [LICENSE](LICENSE).
