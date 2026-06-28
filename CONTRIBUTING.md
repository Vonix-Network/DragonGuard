# Contributing to DragonGuard

Thanks for your interest in DragonGuard! Contributions are welcome.

## Quick workflow

1. **Fork** the repository on GitHub.
2. **Branch** from `master`:
   ```bash
   git checkout -b feature/short-description
   ```
3. **Build & test** locally:
   ```bash
   gradle :core:test :mc-1.18.2:forge:build
   ```
4. **Commit** with a clear message. Reference an issue when relevant.
5. **Push** your branch and open a **Pull Request** against `master`.

## Code style

- Java 17, package root `network.vonix.dragonguard`.
- Core engine code must not import `net.minecraft.*`; loader-specific code
  goes under `mc-<version>/<loader>/`.
- Add JUnit 5 tests for new behavior — happy path, edge case, and one
  failure case at minimum.
- Keep formatting consistent with the surrounding file.

## Reporting bugs / requesting features

Use the GitHub issue templates under `.github/ISSUE_TEMPLATE/`. Include
your Minecraft version, Forge version, modpack name, and reproduction
steps.

## License

By contributing, you agree your contribution will be released under the
project's [MIT license](LICENSE).
