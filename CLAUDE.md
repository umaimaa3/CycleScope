# CycleScope — Claude Code Instructions

## Project Overview
CycleScope is a menstrual cycle tracking application built with:
- **Frontend:** React, Vite, JavaScript
- **Backend:** Spring Boot, Java 21, Spring Data JPA
- **Database:** PostgreSQL

CycleScope is being built as an interactive public portfolio demo using fictional data, not as a production application for real users. See `docs/PROJECT_SPEC.md` Section 3.

## Core Rules
- Read `docs/PROJECT_SPEC.md`, `docs/ARCHITECTURE.md`, `docs/ROADMAP.md`, `docs/TESTING.md`, and `docs/GLOSSARY.md` before making significant changes.
- Consult `docs/GLOSSARY.md` for canonical definitions of project-specific terms. Keep terminology consistent across code, tests, and documentation.
- Follow the established architecture and keep changes focused on the current milestone.
- `CycleHistory` stores confirmed cycles only. Never persist future predictions as cycle-history records.
- Keep business logic and calculations in the backend. The frontend should primarily display backend results.
- Keep `PredictionEngine` focused on pure calculations; it must not access the database.
- Preserve existing behavior unless a change is intentional and approved.
- Do not introduce unnecessary abstractions, dependencies, or unrelated refactors.
- Do not perform destructive database or Git operations without explicit approval.
- Write or update relevant tests and run appropriate checks before marking work complete.
- Update documentation and `ROADMAP.md` when implementation status changes. Mark features complete only when implemented and verified.
- Do not add user accounts, registration, login, or authentication.
- Once demo workspaces exist, scope every query on visitor data to the current workspace, and never modify scenario template data.
- Define demo data relative to the session date; never hardcode calendar dates in seed data.
- Machine learning is not currently planned.

## Working Style
Inspect existing code before editing. Explain the purpose of proposed changes, identify uncertainties, and ask before making significant architectural decisions. Implement one small, reviewable change at a time.
