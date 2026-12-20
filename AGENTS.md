# Project Agent Guidelines (KemCap)

## 1. Use Graphify First (Token-Efficient Codebase Navigation)

A persistent knowledge graph exists at `graphify-out/` (`GRAPH_REPORT.md` and `graph.json`).

- **Before scanning or grepping across the whole repo** for architecture, module relationships, data flows, definitions, callers/callees, or cross-layer traces:
  1. Read `graphify-out/GRAPH_REPORT.md` for high-level structure and god nodes, or
  2. Query `graphify-out/graph.json` using the `graphify` skill (`query`, `def`, `callers`, `callees`, `chain`, `importers`, `path`, `explain`).
  3. Open only the specific source files identified by the graph.
- **Skip the graph** when you already know the exact file path to read or edit.

## 2. Keep Graphify Updated Before Pushing Features

- **Before pushing any feature branch or opening a PR** that adds a **new feature**, adds a **new module/subproject** (e.g. `mobile/`, `ai`), or performs a **structural refactor** (new/renamed/deleted files or cross-module flows), everyone (developers and AI agents) **must** run `/graphify --update` and commit the updated tracked `graphify-out/` artifacts (`graph.json`, `GRAPH_REPORT.md`, `graph.html`, `manifest.json`, `cost.json`).
- Do **not** run graphify updates after minor 1–2 line edits or formatting tweaks.
- Never commit `graphify-out/cache/`, `graphify-out/transcripts/`, `.graphify_python`, or `.graphify_root` (already excluded in `.gitignore`).

## 3. Core Architecture & Development Rules

Refer to `docs/PROJECT_GUIDE.md` and `specs/*/contracts/rest-api.md` for full details. Key non-negotiables:

- **Backend (`backend/`)**: Spring Boot 4.1 + Spring Modulith (`identity`, `catalog`, `scheduling`, `learning`, `billing`, `notification`, `ai`, `shared`). Never access another module's entities, repositories, or tables directly — communicate only via public root-package APIs or application events (`ModularityTests` enforces this).
- **Schema & Security**: Every DB schema change must be a new Flyway migration (never edit merged migrations). Enforce role authorization via `@PreAuthorize` and register every new `/api/v1` endpoint (except `/auth`) in `AuthorizationMatrixIT`.
- **UI & Time**: User-facing copy is in Vietnamese; store timestamps in UTC and display in the user's timezone.
- **Never commit secrets** (CI runs `gitleaks`).
- **Git Commits & Pushes**: Never add `Co-authored-by` (or any AI/model co-author trailer or attribution) to commit messages.
