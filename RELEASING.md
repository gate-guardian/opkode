# Releasing & Publishing Guide

This repository uses [Release Please](https://github.com/googleapis/release-please) for version management and changelog generation, combined with GitHub Actions for verification, artifact publishing, and Dokka API documentation deployment.

During the `0.x` evolution phase, releases default to publishing to a **self-hosted private Maven repository** while preserving full **Maven Central** publishing support for future public releases.

---

## 1. Versioning Model (`0.x` Evolution)

`release-please-config.json` enables pre-1.0 semantic versioning (`bump-minor-pre-major: true` and `bump-patch-for-minor-pre-major: true`):

| Commit / Trailer on `main` | Version Bump (`0.1.0` baseline) | Included in `CHANGELOG.md` |
| :--- | :--- | :--- |
| `fix:`, `perf:`, `revert:`, `feat:` | Patch (`0.1.0` -> `0.1.1`) | Yes (`feat`, `fix`, `perf`, `revert`, `docs`) |
| `feat!:` or `BREAKING CHANGE:` footer | Minor (`0.1.0` -> `0.2.0`) | Yes |
| `docs:`, `style:`, `chore:`, `refactor:`, `test:`, `build:`, `ci:` | No bump (unless `BREAKING CHANGE:`) | `docs` only |
| `Release-As: 1.0.0` commit footer | Explicit version (`1.0.0`) | Per commit type |

Release Please keeps versions synchronized across:
- `.release-please-manifest.json`
- `CHANGELOG.md`
- `gradle.properties` (`VERSION_NAME`)
- `README.md` (marked with `x-release-please-start-version` / `x-release-please-end`)

> [!IMPORTANT]
> PR titles on pull requests to `main` are enforced by CI (`amannn/action-semantic-pull-request`) to follow Conventional Commits. When squash-merging PRs, GitHub uses the PR title as the commit subject on `main`.

---

## 2. GitHub Repository Setup

### 2.1 Repository Variables

| Variable | Allowed Values | Default | Purpose |
| :--- | :--- | :--- | :--- |
| `PUBLISH_TARGET` | `private`, `maven-central`, `both` | `private` | Controls where automated releases publish artifacts. |

### 2.2 Repository Secrets

| Secret | Required | Purpose |
| :--- | :--- | :--- |
| `RELEASE_PLEASE_TOKEN` | Optional (Recommended) | Fine-grained PAT (`Contents: Read and write`, `Pull requests: Read and write`) used by Release Please so automated Release PRs trigger CI workflows and satisfy branch protection. Falls back to `GITHUB_TOKEN` when unset. |

### 2.3 Environment: `private-maven`

Required when `PUBLISH_TARGET` is `private` or `both`. The deploy URL is fixed to `https://repo.morphismmc.net/releases` in `release.yml`; secrets may be configured on the `private-maven` environment or at repository level:

| Secret | Required | Purpose |
| :--- | :--- | :--- |
| `MORPHISMMC_MAVEN_USERNAME` | Yes | HTTP Basic authentication username or token user for `repo.morphismmc.net`. |
| `MORPHISMMC_MAVEN_PASSWORD` | Yes | HTTP Basic authentication password or access token. |
| `SIGNING_IN_MEMORY_KEY` | Optional | ASCII-armored GPG private key. If set, all publications are signed automatically. |
| `SIGNING_IN_MEMORY_KEY_ID` | Optional | 8-character GPG key ID (required for subkeys or when not using the primary key). |
| `SIGNING_IN_MEMORY_KEY_PASSWORD` | Optional | Passphrase for `SIGNING_IN_MEMORY_KEY`. |

### 2.4 Environment: `maven-central`

Required when `PUBLISH_TARGET` is `maven-central` or `both`:

| Secret | Required | Purpose |
| :--- | :--- | :--- |
| `MAVEN_CENTRAL_USERNAME` | Yes | Sonatype Central Portal user token username. |
| `MAVEN_CENTRAL_PASSWORD` | Yes | Sonatype Central Portal user token password. |
| `SIGNING_IN_MEMORY_KEY` | Yes | ASCII-armored GPG private key (mandatory for Maven Central). |
| `SIGNING_IN_MEMORY_KEY_ID` | Optional | 8-character GPG key ID. |
| `SIGNING_IN_MEMORY_KEY_PASSWORD` | Optional | Passphrase for `SIGNING_IN_MEMORY_KEY`. |

### 2.5 GitHub Pages (`github-pages` Environment)

Enable **Settings -> Pages -> Build and deployment -> Source: GitHub Actions**.
Every automated release builds the aggregated Dokka HTML site (`opkode-core`, `opkode-commons`, `opkode-tree`, `opkode-util`) and deploys it to GitHub Pages.

---

## 3. Release Lifecycle

1. **Develop & Merge**: Merge Conventional Commit PRs into `main`.
2. **Release PR**: On every push to `main`, `release.yml` (`release-please` job) opens or updates a Release PR updating `.release-please-manifest.json`, `CHANGELOG.md`, `gradle.properties`, and `README.md`.
3. **Create Release**: Merging the Release PR triggers `release-please` to create the Git tag (`vX.Y.Z`) and GitHub Release.
4. **Verify**: The `verify` job checks out `refs/tags/vX.Y.Z`, verifies `VERSION_NAME` in `gradle.properties` matches the tag and is not a `-SNAPSHOT`, validates the Gradle wrapper, and runs `./gradlew check`.
5. **Publish & Docs**: Depending on `vars.PUBLISH_TARGET` (default `private`), `publish-private` and/or `publish-maven-central` publish `opkode-core`, `opkode-commons`, `opkode-tree`, `opkode-util`, and `opkode-bom`. In parallel, `deploy-docs` builds and deploys the aggregated Dokka site to GitHub Pages.

---

## 4. Switching to Maven Central (Graduating from Private Repo)

When ready to publish publicly to Maven Central:

1. Ensure the `maven-central` environment has `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, and `SIGNING_IN_MEMORY_KEY` configured.
2. Update repository variable `PUBLISH_TARGET` to `maven-central` (or `both` during a transition period).
3. To re-publish an existing tag (for example `v0.x.y`) to Maven Central without cutting a new version, trigger **Actions -> Release -> Run workflow** with:
   - `tag`: `v0.x.y`
   - `target`: `maven-central` (or `both`, or `docs-only` to only redeploy Dokka Pages).
   - `ref` (optional): git ref or SHA to build and publish instead of the tag contents — e.g. `main` to republish the same `VERSION_NAME` after build-level changes, without moving the release tag.

---

## 5. Local Verification & Publishing

Run inside the Nix development shell (`nix develop`):

```bash
# Enable repository-managed Git hooks (Conventional Commits + pre-push Spotless check)
./gradlew installGitHooks

# Run full verification: tests, Kotlin ABI checks, Spotless, Detekt, Dokka HTML, Kover XML
./gradlew verifyAll

# Generate aggregated Dokka API docs (output: build/dokka/html)
./gradlew buildDocs

# Generate aggregated Kover coverage reports (output: build/reports/kover/)
./gradlew coverageReport

# Publish all modules + BOM to ~/.m2/repository
./gradlew publishToMavenLocal

# Publish to a private Maven repository (or file:// staging directory)
./gradlew publishToPrivateRepository \
  -PprivateRepoUrl="https://repo.morphismmc.net/releases" \
  -PprivateRepoUsername="deployer" \
  -PprivateRepoPassword="secret"
```
