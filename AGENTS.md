# Repository instructions

## Package Manager

- Always use `pnpm` instead of `npm` for installing, updating, or removing dependencies.
- Use `pnpm install` instead of `npm install`.
- Use `pnpm run <script>` or `pnpm <script>` to execute package scripts.
- Use `pnpm dlx` instead of `npx` when appropriate.
- Prefer `pnpm-lock.yaml` for dependency locking.
- Do not switch package managers unless explicitly instructed by the user.

## Git Naming

- Write every commit message following the Conventional Commits format, always in English, even if the code, comments or conversation are in Spanish.
- Use the structure `<type>(<scope>): <short description>`, or `<type>: <short description>` when no existing scope fits.
- The type must be one of `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore` or `revert`.
- Use only scopes that are already defined in the project, and never invent new ones. If the change does not clearly fit any existing scope, omit the scope entirely instead of forcing a close-but-wrong one, and if a change touches several scopes, either omit the scope or split it into separate commits.
- Write the description in the imperative mood (for example "add", not "added" or "adds"), starting with a lowercase letter, with no trailing period and a maximum of about 72 characters.
- Add a body only when the "why" is not obvious, separated from the description by a blank line, and use a `BREAKING CHANGE:` footer for breaking changes.
- Name branches with a semantic prefix and a short kebab-case description, such as `feat/app-selection`, `fix/session-lock`, or `docs/commit-conventions`. Branch names must never start with `codex` (including `codex/`).

## Architecture

- Organize new application code by **feature first**, so a feature's UI, domain rules, and data access stay together. Prefer a cohesive feature module with a small public interface over adding unrelated files to global `ui`, `domain`, or `data` packages.
- Keep shared code only for behavior or concepts used by multiple features. A feature should depend on another feature through its public interface, not reach into its internal implementation.
- Apply this structure incrementally. When changing an existing feature, follow its current organization unless the task includes moving that feature; avoid broad package moves as incidental cleanup.
- Keep domain documentation aligned with feature ownership: use the root glossary for shared vocabulary and add context-level docs only when a feature has a distinct domain model.

## Android verification

- After installing an Android build, launch it on the target device and confirm the main screen opens without a crash before reporting success.
- When verifying uninstall behavior, first confirm the launch check passed, then uninstall the same package from the same target device and confirm Android reports success. Warn the user first if uninstalling would remove app data they asked to preserve.

## Verification on main

- Integrate every change into `main`, then run the applicable checks from `main` before reporting the change complete.
- Build and install Android releases for user verification from `main`; confirm the installed build contains the change being reported.

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues for `Jeanspkdz/jp_freedom`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the five default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Use the single-context glossary and ADR layout. See `docs/agents/domain.md`.
