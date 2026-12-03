---
name: add-metadata-field
description: Add a new metadata field from a TDRD "New Metadata Field" Jira card, in da-metadata-schema (base schema, config.json downloads/exports, validation messages, quick guide) and tdr-consignment-api-data (FileProperty DB migration). Use when asked to "add new metadata field <Jira link or key>" or to implement a TDRD card that introduces a metadata property.
---

# Add a new metadata field from a Jira card

The Jira card link or key is: $ARGUMENTS

Two local repositories are changed, each on its own branch with its own commit:

- `da-metadata-schema` (this repository) — steps 2–10. Paths are relative to its root (when users say `main/...` they mean the `main` branch, not a folder).
- `tdr-consignment-api-data` — step 11. Expected at `../tdr-consignment-api-data` (sibling of this repo). If it is not there, ask the user for its path; do not clone it without asking.

## 1. Read the card

1. Check `acli jira auth status` reports site `national-archives.atlassian.net`. If not authenticated, stop and tell the user.
2. Run `python3 .github/skills/add-metadata-field/jira_card_to_text.py "<link or key>"`. It accepts board URLs (`...selectedIssue=TDRD-1234`), `/browse/` URLs or bare keys and prints the summary, description, other rich-text fields and comments.
3. From the **Requirements** section of the description extract:
   - User-facing column name (e.g. `witness reference number`)
   - System column name (e.g. `witness_reference_number`) — this is the property key everywhere
   - Type, max length, optional/required, allowable values, dependencies on other fields
   - Additional validation (e.g. "No line breaks")
   - Which downloads/exports, `Editable` and `Column index` for each
   - Validation messages (copy verbatim)
   - Quick guide instructions (details, format, TDR requirement, example, or "DO NOT ADD")
4. Read comments for later changes to the requirements. If anything needed is missing, contradictory, or the card is not a metadata field card, use `ask_user` before editing. Never invent validation-message text.

## 2. Branch

If on `main`, create `TDRD-<number>-<short-kebab-summary>` from an up-to-date `main`. If already on a branch named for this card, use it. Ensure the working tree is clean first.

## 3. Base schema — `metadata-schema/baseSchema.schema.json`

Add a property named with the system column name, inserted **before `asset_id`** (which stays last). Follow existing entries. For an optional text field, max N chars, no line breaks:

```json
"witness_reference_number": {
  "description": "The witness reference number",
  "type": [
    "string",
    "null"
  ],
  "maxLength": 50,
  "pattern": "^[^\\r\\n]*$"
}
```

- Optional → include `"null"` in `type`. Required → see step 8.
- "No line breaks" → `"pattern": "^[^\\r\\n]*$"`; any other pattern must come from the card.
- `description`: short sentence from the card; if none, derive from the field name (e.g. "The witness reference number").
- Dates, integers, booleans, arrays and enums: copy the shape of an existing property of the same kind (e.g. `end_date`, `closure_period`, `foi_exemption_asserted`, `language`/`foi_exemption_code`).

## 4. Config — `config-schema/config.json`

Add a `configItems` entry inserted **immediately before the `asset_id` entry** (the last item):

```json
{
  "key": "witness_reference_number",
  "$ref": "classpath:/metadata-schema/baseSchema.schema.json#/properties/witness_reference_number",
  "propertyType": "Supplied",
  "expectedTDRHeader": true,
  "allowExport": true,
  "alternateKeys": [
    {
      "tdrFileHeader": "witness reference number",
      "tdrDataLoadHeader": "WitnessReferenceNumber"
    }
  ],
  "downloadFilesOutputs": [
    {
      "domain": "MetadataReviewDetailTemplate",
      "columnIndex": 31,
      "editable": true
    },
    {
      "domain": "BagitExportTemplate",
      "columnIndex": 45,
      "editable": false
    }
  ]
}
```

Mapping rules:

| Card says | Config |
|---|---|
| User-facing column name | `alternateKeys[0].tdrFileHeader` |
| (not on card) DB/data-load name | `alternateKeys[0].tdrDataLoadHeader` = system name in PascalCase (`witness_reference_number` → `WitnessReferenceNumber`) unless the card specifies one |
| Added to the user-facing metadata download | `domain: "MetadataDownloadTemplate"`, `editable` per card |
| TNA User metadata download | `domain: "MetadataReviewDetailTemplate"`, `editable` per card |
| Bagit Export / TDR Export `file-metadata.csv` | `domain: "BagitExportTemplate"`, `editable: false`, `allowExport: true` |
| Not exported | `allowExport: false`, no `BagitExportTemplate` output |
| `Column index: end` | (highest existing `columnIndex` for **that domain**) + 1 |
| A specific column index | use it, then shift later columns in that domain up by 1 so indexes stay unique |
| User-supplied field | `propertyType: "Supplied"` |

`expectedTDRHeader` controls whether the column is **allowed in an uploaded metadata CSV**. It is not about which download the field appears in. `tdr-draft-metadata-validator` (`validateAdditionalHeaders` in the `tdr-draft-metadata-checks` lambda) rejects the whole upload with `ADDITIONAL_HEADER` if any column maps to a property whose `expectedTDRHeader` is not `true`. Users and TNA users edit the `MetadataDownloadTemplate` / `MetadataReviewDetailTemplate` downloads and upload them again, so:

- `editable: true` in `MetadataDownloadTemplate` **or** `MetadataReviewDetailTemplate` → `expectedTDRHeader: true`. This includes "TNA User download ONLY" fields, e.g. `inventor`.
- Otherwise (BagIt export only, or non-editable display only) → `expectedTDRHeader: false`, e.g. `citable_ref_prefix`, `held_by`.

`ConfigUtilsSpec` enforces the first rule ("mark properties that are editable in a re-uploadable download as expected TDR headers").

Compute the current highest index per domain rather than guessing:

```bash
python3 -c "
import json
from collections import defaultdict
m = defaultdict(int)
for i in json.load(open('config-schema/config.json'))['configItems']:
    for o in i.get('downloadFilesOutputs', []):
        m[o['domain']] = max(m[o['domain']], o['columnIndex'])
print(dict(m))"
```

Only add the `downloadFilesOutputs` that the card asks for. Keep the order of outputs as MetadataDownloadTemplate, MetadataReviewDetailTemplate, BagitExportTemplate.

## 5. Validation messages — `validation-messages/validation-messages.properties`

Append the card's messages verbatim at the **end of the `SCHEMA_BASE.*` block** (immediately before the first `ROW_VALIDATION.*` line). Format: `SCHEMA_BASE.<system_name>.<errorKey>=<message>`. There should be one message for each validation keyword in the base schema entry (`type`, `maxLength`, `pattern`, `format`, `enum`, ...). If the card lacks a message for a keyword, ask the user.

## 6. Quick guide — `guidance/metadata-template.json`

Only if the card asks (skip if it says "DO NOT ADD TO QUICK GUIDE" or the field is not in the user-facing download). Append an object with `property` (user-facing name), `details`, `format`, `tdrRequirement`, `example` taken from the card.

## 7. Tests — `src/test/scala/uk/gov/nationalarchives/tdr/schemautils/ConfigUtilsSpec.scala`

- `propertyKeys.size should equal(N)` → +1
- `getPropertiesByPropertyType("Supplied")` list → append the new key in config order (it appears after the previous last Supplied key)
- `downloadFileDisplayProperties("<domain>").length shouldBe N` → +1 for each domain the field was added to

## 8. Only if the card requires it

- Allowed values list → add a definition to `metadata-schema/definitionsSchema.schema.json` and reference it.
- Depends on another property → `metadata-schema/relationshipSchema.schema.json` (+ messages under `SCHEMA_RELATIONSHIP.*`).
- Required column in the upload → add to `required` in `metadata-schema/requiredSchema.schema.json`.
- Loaded from SharePoint → `metadata-schema/dataLoadSharePointSchema.schema.json` and a `sharePointTag` alternate key.
- Card asks for the change behind a feature flag / `METADATA_VERSION_OVERRIDE` → follow `METADATA_VERSION_OVERRIDE.md` instead of editing the default files.

## 9. Validate

```bash
python3 -c "import json; [json.load(open(f)) for f in ['config-schema/config.json','metadata-schema/baseSchema.schema.json','guidance/metadata-template.json']]; print('json ok')"
sbt -batch test
```

All tests must pass. Also confirm `git diff` contains only the intended changes.

## 10. Commit

Stage only the files you changed and commit:

```
TDRD-<number> - Add <system_name> metadata field

<One or two lines: schema constraints, which downloads/exports, messages.>

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
```

Do not push or open a PR unless asked.

## 11. FileProperty migration — `tdr-consignment-api-data`

Every new field needs a row in the `FileProperty` table, added by a Flyway migration in `lambda/src/main/resources/db/migration/`.

1. In `../tdr-consignment-api-data`, ensure the working tree is clean, then `git fetch origin && git switch master && git pull --ff-only origin master`.
2. Create the branch with the **same name** as the da-metadata-schema branch (e.g. `TDRD-1891-op-resolve-witness-reference-number`). If it already exists, switch to it and check whether the migration already exists (`grep -rl "'<system_name>'" lambda/src/main/resources/db/migration`) — don't add it twice.
3. Pick the next version: highest `V<number>` in the migration folder + 1, compared numerically (`ls lambda/src/main/resources/db/migration | sort -V | tail`; ignore the lower-case `v105__...` file). Check no open PR/remote branch already uses that number (`gh pr list --repo nationalarchives/tdr-consignment-api-data --state open` and `git branch -r`); if one does, use the next free number and tell the user.
4. Create `V<next>__add_<system_name>_to_file_properties.sql` (snake_case name, double underscore) following the latest FileProperty migration (`V2181__add_file_properties.sql`):

   ```sql
   -- Add WitnessReferenceNumber property

   INSERT INTO "FileProperty" ("Name", "FullName", "Datatype")
   VALUES ('WitnessReferenceNumber', 'witness_reference_number', 'text');
   ```

   - `Name` = the `tdrDataLoadHeader` used in config.json (PascalCase).
   - `FullName` = the system column name (snake_case).
   - `Datatype` from the base schema type (as used by existing rows): string, enum or array → `text`; date → `datetime`; integer → `integer`; boolean → `boolean`; number → `decimal`.
   - Multiple fields from one card may share one migration with multiple `VALUES` rows.
5. Verify by applying **all** migrations to a throwaway Postgres (requires Docker; use a non-default port so you don't clash with a local DB on 5432):

   ```bash
   docker run -d --rm --name fileprop-check -e POSTGRES_USER=tdr -e POSTGRES_PASSWORD=password \
     -e POSTGRES_DB=consignmentapi -p 55432:5432 postgres:17
   until docker exec fileprop-check pg_isready -U tdr -d consignmentapi; do sleep 1; done; sleep 2
   DB_PORT=55432 sbt -batch flywayMigrate
   docker exec fileprop-check psql -U tdr -d consignmentapi \
     -c "SELECT \"Name\",\"FullName\",\"Datatype\" FROM \"FileProperty\" WHERE \"FullName\" = '<system_name>';"
   docker stop fileprop-check
   ```

   The migration must apply successfully and the query must return the new row. Always stop the container, even on failure. If Docker isn't available, say the migration was not executed.
6. Commit only the migration file:

   ```
   TDRD-<number> - Add <system_name> to FileProperty table

   Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
   ```

   Do not push or open a PR unless asked.

## 12. Report

Summarise briefly for both repositories: branch, commit, files changed, column indexes chosen, migration version, and the `tdrDataLoadHeader`/`Name` and description used (as these are inferred). List card items still outstanding (e.g. "Update E2E Tests", Data Services sign-off before production deploy).
