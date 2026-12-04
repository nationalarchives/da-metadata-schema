---
name: add-environmental-override
description: Put metadata schema changes behind a METADATA_VERSION_OVERRIDE and enable that override in tdr-terraform-environments. Use when asked to add an environmental override for metadata fields or to test metadata changes outside production.
---

# Add an environmental metadata override

The request is: $ARGUMENTS

Work in `da-metadata-schema` and `../tdr-terraform-environments`. If the Terraform repository is missing, ask for its location rather than cloning it. Follow `METADATA_VERSION_OVERRIDE.md` and inspect the repositories' current files and Git history before making changes.

## 1. Identify the change and prefix

1. Determine the Jira key, fields or other metadata changes to gate, the intended environments, and the schema branch and its base. Use the user's explicit instructions when provided. If these cannot be determined confidently, ask the user.
2. Use a descriptive prefix derived from the Jira key, such as `TDRD-1891-`, including the trailing hyphen. For multiple cards or an existing prefix, confirm the intended prefix if it is unclear.
3. Inspect the worktree and compare the schema branch with its up-to-date base, including any relevant uncommitted changes. Identify the exact feature changes separately from unrelated work. Never discard or commit someone else's uncommitted changes without permission. Honour an explicit request to use the current branch.

## 2. Create the schema overrides

1. Identify every JSON file whose feature-specific behaviour differs from the intended default, such as `config-schema/config.json` and `metadata-schema/baseSchema.schema.json`. Include required, relationship, definitions or guidance files only where the feature changes them and their consumers support the override.
2. Create the corresponding prefixed files in the same directories. Each must be a complete file containing the intended default content plus the feature changes: files are selected independently and are not merged. Preserve unrelated changes. Do not overwrite an existing prefixed file without inspecting it and resolving conflicts with the user.
3. Remove only the feature-specific changes from the default JSON files so the feature does not affect non-overridden environments. Preserve unrelated changes and established `$ref` conventions; verify that consumers resolve references using the intended override.
4. Keep validation messages in `validation-messages/validation-messages.properties` when they are shared, as in previous overrides; do not remove the feature's messages. Do not create a prefixed file where the consumer does not support one. If the necessary behaviour cannot be isolated with the existing override mechanism, explain the limitation and ask before changing the design.
5. Update tests to exercise the feature against the prefixed schema and verify both default and overridden config behaviour, including field presence, mappings and relevant download/export outputs. Ensure default expectations still apply without the override. Retain tests for existing behaviour.

## 3. Validate and publish schema changes

1. Parse all changed JSON files and run the existing tests in both modes:

   ```bash
   sbt -batch test
   METADATA_VERSION_OVERRIDE=<prefix> sbt -batch test
   ```

   Replace `<prefix>` with the actual prefix, including its trailing hyphen. Check the diff and verify that default files exclude only the intended feature and the prefixed files include it. Report any failed or unavailable checks.
2. Commit only the intended changes on the schema branch with a descriptive Jira-keyed message and the `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>` trailer, then push it, unless the user says not to. Do not include unrelated pre-existing changes.

## 4. Enable the override in Terraform

1. Inspect `root_locals.tf` and its Git history for `metadata_version_override`; identify the Terraform repository's current default branch. Fetch the remote and create a feature branch from the up-to-date default branch, preferably using the schema branch name. Do not overwrite an existing branch. If a matching branch exists, inspect it and ask before modifying it.
2. Preserve any unrelated changes in the Terraform checkout, including modified submodules. If necessary, create an isolated Git worktree for the feature branch instead of switching or cleaning that checkout.
3. For an override requested in all non-production environments, follow the existing pattern:

   ```hcl
   metadata_version_override = local.environment == "prod" ? "" : "TDRD-1891-"
   ```

   Substitute the chosen prefix. For a different requested scope, adapt the condition to those environments. If another override is already active, do not silently replace it: a single prefix is selected, so ask how to handle the conflict.
4. Run `terraform fmt -check root_locals.tf` and validate that the expression selects the expected prefix in every intended environment and an empty value elsewhere. Use an isolated `terraform console` or an existing test; do not run `terraform apply`. Report if a full Terraform validation or plan could not be run.
5. Commit only the intended Terraform changes with the Copilot co-author trailer and push the feature branch, unless the user says not to. If an isolated worktree was created, remove only that worktree after confirming it is clean and the push succeeded. Do not create a pull request unless asked.

## 5. Report

Report the prefix, files, branches and commit/push status, and test results. Explain that an environment must receive both the schema release containing the prefixed files and the Terraform configuration before the override takes effect. If a matching file is absent, consumers using the override lookup fall back to its default file.
