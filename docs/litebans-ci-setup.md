# Real LiteBans CI integration

SourceAdmin's LiteBans integration is compile-only and does not bundle or redistribute LiteBans. The optional real-provider CI matrix can run against the licensed LiteBans 2.19.0 JAR without placing that JAR in this public repository.

## One-time private asset setup

1. Create a **private** GitHub repository dedicated to licensed CI assets, for example `Mine-Source/Source-Litebans-Test-Private`.
2. Upload the purchased JAR as `LiteBans.jar` at the repository root. Do not upload it to `Mine-Source/Source-Admin`.
3. Confirm the uploaded file is the same build supplied for this test:

   - Plugin version: `2.19.0`
   - SHA-256: `c8e310f6b41e6ec7f95192ffbd9b55008ab64cbb76310d60db576f745424053c`

4. Create a fine-grained personal access token scoped only to that private asset repository, with **Contents: Read-only**.
5. In `Mine-Source/Source-Admin` → Settings → Secrets and variables → Actions, add:

   - Repository variable `LITEBANS_ASSET_REPOSITORY` = `Mine-Source/Source-Litebans-Test-Private` (replace with the actual private repository).
   - Repository variable `LITEBANS_ASSET_REF` = `main` (optional; defaults to `main`).
   - Repository variable `LITEBANS_ASSET_PATH` = `LiteBans.jar` (optional; defaults to `LiteBans.jar`).
   - Repository secret `LITEBANS_ASSET_TOKEN` = the read-only token.

Once `LITEBANS_ASSET_REPOSITORY` is set, the `LiteBans 2.19.0` matrix entry is enabled. The workflow downloads the JAR into the ephemeral runner, verifies its exact SHA-256 and plugin version, then starts it alongside Paper and SourceAdmin. The JAR is not uploaded as an Actions artifact or copied into SourceAdmin's build.

If the repository variable is absent, the LiteBans matrix entry is skipped; AdvancedBan and LibertyBans tests continue normally. GitHub Actions reads repository variables and secrets when a workflow run starts; adding or correcting them does not change a run that is already in progress. After setup, start a **new** workflow run (for example, push a commit to a `work/sourceadmin-*` branch or use `workflow_dispatch`).

For a repeatable real-provider run, verify the variable is a **Repository variable** (not an environment-only variable) and the token is a **Repository secret** named exactly `LITEBANS_ASSET_TOKEN`. Do not paste the token into logs, workflow files, commits, or chat. The download step validates the JAR checksum and plugin version before compiling or starting Paper.

## What the LiteBans probe exercises

- Permanent and temporary bans, including duplicate-active-ban rejection.
- Ban revocation and active-state lookup.
- Permanent and temporary mutes and unmute.
- Warning creation, count and history.
- Provider activation only after the exact configured version is accepted.

These are ephemeral CI data only. They do not touch a production LiteBans database.

## Completed real-provider validation

A one-time real integration run completed successfully on 2026-12-12:

- LiteBans: `2.19.0`
- Paper: `1.21.11`, build `132`
- Licensed JAR SHA-256: `c8e310f6b41e6ec7f95192ffbd9b55008ab64cbb76310d60db576f745424053c`
- Result: `REAL_PROVIDER_BACKEND_OK: LiteBans 2.19.0`

The probe exercised permanent and temporary bans, duplicate rejection, ban revocation, permanent and temporary mutes, unmute, warnings, history, counts, and player-sender operation. The run is available at https://github.com/Mine-Source/Source-Admin/actions/runs/48942852599.

The temporary public copy of the licensed JAR was removed from the current `main` tree after validation. Future repeatable LiteBans CI runs must use the private asset-repository setup above.
