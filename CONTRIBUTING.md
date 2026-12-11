# Contribution guidelines

## Workflow

1. Select an Issue from the current iteration.
2. Create a short-lived branch from `main`.
3. Use a descriptive branch name, such as `feature/request-search`, `bugfix/login-validation`, or `architecture/persistence-baseline`.
4. Commit small, coherent changes and reference the related Issue.
5. Open a Pull Request toward `main`.
6. Obtain the required review and ensure that all automated checks pass.
7. Merge the Pull Request and delete the branch.

## Definition of Done

An item is Done when:

- all acceptance criteria have been satisfied;
- the implementation has been reviewed through a Pull Request;
- automated tests have been added or updated where appropriate;
- all tests and build checks pass;
- relevant documentation and architectural decisions have been updated;
- no credentials, personal data or generated build artefacts have been committed;
- the related Issue and Project fields have been updated.

## Commit messages

Use concise imperative messages. When appropriate, reference the Issue, for example:

```text
Add request status validation (#42)
```

## Intellectual property and external materials

Contributors must not add source code, documents, images, datasets or other
materials unless their use is permitted by the applicable license.

External materials must be properly attributed, and their licenses must be
compatible with the intended use of the project.
