# Field KDoc in generated Kotlin

The capability ID refers to its original input format. [Model-driven generation](../../archive/2026-12-11-keel-model-driven-generation/verification.md) retired Design JSON as an input. The following requirements apply to fields projected from model slices, not to a second parser.

## Requirement: field descriptions reach generated Kotlin KDoc

### Scenario: request field description
- **GIVEN** a supported model operation declares an `input` field with a name, type and a non-blank `description`
- **WHEN** Keel loads the model and generates the corresponding Kotlin type
- **THEN** the canonical field retains the description
- **AND** the generated Kotlin field is preceded by a KDoc block containing the sanitized description
- **AND** the field name, rendered type, nullability, default value, order, and imports remain unchanged.

### Scenario: result field description
- **GIVEN** a supported model operation declares an `output` field with a non-blank `description` projected into canonical `resultFields`
- **WHEN** Keel generates the corresponding result fields
- **THEN** each described result field receives the same KDoc projection rules as request fields.

### Scenario: nested field description
- **GIVEN** a design field resolves to a nested canonical value definition whose fields contain descriptions
- **WHEN** the generator renders nested Kotlin value types
- **THEN** described nested fields receive KDoc using the same sanitizer and omission rules.

### Scenario: absent or blank description
- **GIVEN** a field has no `description`, an empty description, or whitespace-only description
- **WHEN** the field is rendered
- **THEN** no empty KDoc block is generated
- **AND** the existing field output remains unchanged.

### Scenario: unsafe KDoc text
- **GIVEN** a field description contains `*/`
- **WHEN** Keel renders the field KDoc
- **THEN** the generated source remains syntactically valid
- **AND** the closing sequence is sanitized consistently with existing description handling.

### Scenario: descriptions remain optional
- **GIVEN** a valid model slice without field descriptions
- **WHEN** it is parsed and generated
- **THEN** parsing succeeds and existing generated semantics remain unchanged.

### Scenario: analyzer boundary
- **GIVEN** generated Kotlin contains field KDoc from model descriptions
- **WHEN** the code-analysis pipeline processes the generated source
- **THEN** [structural verification](../code-model-verification/spec.md) does not require the retired design metadata annotations
- **AND** it does not need to parse KDoc or ordinary comments.

## Acceptance

- A1: parser/model preservation is covered by focused source-provider/model tests.
- A2: render model and sanitizer behavior is covered by focused generator tests, including missing, blank, multiline, and `*/` descriptions.
- A3: every default design template that emits request/result/nested fields projects field KDoc without changing existing field code.
- A4: Keel full relevant test suites and a clean build pass.
- A5: an integration fixture with model field descriptions generates compilable Kotlin containing the expected KDoc on input and output fields.
- A6: Analyzer independence from KDoc and the unchanged behavior of fields without descriptions are explicitly tested or verified.
