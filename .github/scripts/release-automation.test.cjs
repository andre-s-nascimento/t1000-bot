const { test, mock } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const automation = require("./release-automation.cjs");

const NOTES = "### Fixed\n\n- Corrige a publicação.";
const CHANGELOG = `# Changelog\n\n## [Unreleased]\n\n- Em desenvolvimento.\n\n## [2.15.1] — 2027-01-01\n\n${NOTES}\n\n## [2.15.0]\n\n- Versão anterior.`;
const notFound = () =>
  Promise.reject(Object.assign(new Error("Not found"), { status: 404 }));
const ok = (data = {}) => mock.fn(async () => ({ data }));

function api() {
  return {
    context: {
      repo: { owner: "owner", repo: "bot" },
      ref: "refs/heads/hotfix/ajustes",
      sha: "new-commit",
      eventName: "workflow_dispatch",
      payload: { before: "previous-commit" },
    },
    core: { notice: mock.fn() },
    github: {
      paginate: mock.fn(async () => []),
      rest: {
        issues: { getLabel: ok(), createLabel: ok(), addLabels: ok() },
        pulls: {
          list: ok([]),
          create: ok({
            number: 7,
            html_url: "https://github.com/owner/bot/pull/7",
          }),
          update: ok(),
        },
        repos: {
          compareCommitsWithBasehead: ok({ commits: [], ahead_by: 1 }),
          listPullRequestsAssociatedWithCommit: mock.fn(),
          getContent: ok({
            type: "file",
            encoding: "base64",
            content: Buffer.from("version = '2.15.0'").toString("base64"),
          }),
          getReleaseByTag: mock.fn(notFound),
          createRelease: ok(),
          updateRelease: ok(),
        },
        git: { getRef: mock.fn(notFound), createRef: ok(), getTag: ok() },
      },
    },
  };
}

async function project(run) {
  const original = process.cwd();
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "t1000-actions-test-"));
  fs.writeFileSync(path.join(root, "build.gradle"), "version = '2.15.1'\n");
  fs.writeFileSync(path.join(root, "CHANGELOG.md"), CHANGELOG);
  try {
    process.chdir(root);
    await run();
  } finally {
    process.chdir(original);
    fs.rmSync(root, { recursive: true });
  }
}

test("extrai somente a seção da versão, inclusive com CRLF", () => {
  assert.equal(automation.releaseNotes("2.15.1", CHANGELOG), NOTES);
  assert.equal(
    automation.releaseNotes("2.15.0", CHANGELOG),
    "- Versão anterior.",
  );
  assert.equal(
    automation.releaseNotes("2.15.1", CHANGELOG.replaceAll("\n", "\r\n")),
    NOTES,
  );
  assert.throws(
    () => automation.releaseNotes("2.16.0", CHANGELOG),
    /não contém/,
  );
  assert.throws(
    () => automation.releaseNotes("2.15.1", "## [2.15.1]\n\n### Fixed\n"),
    /não contém alterações/,
  );
});

test("valida a versão do build sem aceitar fallback silencioso", () => {
  assert.equal(
    automation.appVersion('group = "bot"\nversion = "2.15.1"\n'),
    "2.15.1",
  );
  assert.throws(
    () => automation.appVersion("version = 'invalid'"),
    /não encontrada/,
  );
});

test("atualiza somente o bloco automático e mantém descrição e checklist manuais", () => {
  const first = automation.managedBody(
    "Descrição manual\n\n- [x] Testado",
    "Notas antigas",
  );
  const edited = `${first}\n\nValidação manual adicional`;
  const updated = automation.managedBody(edited, "Notas novas");
  assert.match(updated, /Descrição manual/);
  assert.match(updated, /- \[x\] Testado/);
  assert.match(updated, /Validação manual adicional$/);
  assert.ok(!updated.includes("Notas antigas"));
  assert.equal(automation.managedBody(updated, "Notas novas"), updated);
  assert.throws(
    () => automation.managedBody("<!-- t1000:changelog:start -->", "Notas"),
    /Marcadores/,
  );
});

test("cria hotfix com versão, changelog e label; não depende do nome conter versão", async () => {
  await project(async () => {
    const state = api();
    state.github.rest.issues.getLabel = mock.fn(notFound);
    await automation.createBranchPR(state, "hotfix");
    const input = state.github.rest.pulls.create.mock.calls[0].arguments[0];
    assert.equal(input.base, "main");
    assert.equal(input.head, "hotfix/ajustes");
    assert.match(input.title, /v2.15.1/);
    assert.ok(input.body.includes(NOTES));
    assert.ok(!input.body.includes("Versão anterior"));
    assert.equal(state.github.rest.issues.createLabel.mock.callCount(), 1);
    assert.deepEqual(
      state.github.rest.issues.addLabels.mock.calls[0].arguments[0].labels,
      ["hotfix"],
    );
  });
});

test("atualiza PR existente sem duplicar nem substituir título manual", async () => {
  await project(async () => {
    const state = api();
    const pr = {
      number: 7,
      title: "Título manual",
      body: "Texto manual",
      html_url: "pr/7",
    };
    state.github.rest.pulls.list = ok([pr]);
    state.github.rest.pulls.update = mock.fn(async (input) => {
      pr.body = input.body;
      return { data: pr };
    });
    await automation.createBranchPR(state, "hotfix");
    await automation.createBranchPR(state, "hotfix");
    assert.equal(state.github.rest.pulls.create.mock.callCount(), 0);
    assert.equal(state.github.rest.pulls.update.mock.callCount(), 1);
    assert.equal(pr.title, "Título manual");
    assert.match(pr.body, /^Texto manual/);
    assert.ok(
      !("title" in state.github.rest.pulls.update.mock.calls[0].arguments[0]),
    );
  });
});

test("release exige concordância entre branch, build e changelog", async () => {
  await project(async () => {
    const state = api();
    state.context.ref = "refs/heads/release/v2.15.0";
    await assert.rejects(
      automation.createBranchPR(state, "release"),
      /deve corresponder/,
    );
    state.context.ref = "refs/heads/release/v2.15.1";
    await automation.createBranchPR(state, "release");
    assert.equal(
      state.github.rest.pulls.create.mock.calls[0].arguments[0].title,
      "chore: release v2.15.1",
    );
    state.context.ref = "refs/heads/main";
    await assert.rejects(
      automation.createBranchPR(state, "hotfix"),
      /Selecione uma branch/,
    );
  });
});

test("coleta issues dos merges efetivamente contidos na release, com paginação e deduplicação", async () => {
  const state = api();
  state.github.rest.repos.compareCommitsWithBasehead = mock.fn(
    async ({ page }) => ({
      data: {
        commits:
          page === 1
            ? Array(100).fill({ sha: "merge-a" })
            : [{ sha: "merge-b" }],
      },
    }),
  );
  state.github.paginate = mock.fn(async (_, { commit_sha }) => [
    {
      number: commit_sha === "merge-a" ? 1 : 2,
      merged_at: "today",
      merge_commit_sha: commit_sha,
      body: "Closes #12\nFixes #2\nFixes other/repo#99",
    },
    {
      number: 3,
      merged_at: null,
      merge_commit_sha: commit_sha,
      body: "Closes #50",
    },
    {
      number: 4,
      merged_at: "today",
      merge_commit_sha: "outside",
      body: "Closes #60",
    },
  ]);
  assert.equal(
    await automation.closingIssues(
      state.github,
      state.context.repo,
      "release/v2.15.1",
    ),
    "Closes #2\nCloses #12",
  );
  assert.equal(
    state.github.rest.repos.compareCommitsWithBasehead.mock.callCount(),
    2,
  );
});

test("a versão do build cria a tag mesmo sem versão no título do merge", async () => {
  await project(async () => {
    const state = api();
    state.context.eventName = "push";
    await automation.tagMain(state);
    assert.deepEqual(
      state.github.rest.git.createRef.mock.calls[0].arguments[0],
      {
        ...state.context.repo,
        ref: "refs/tags/v2.15.1",
        sha: "new-commit",
      },
    );
  });
});

test("push sem mudança de versão não tenta publicar novamente", async () => {
  await project(async () => {
    const state = api();
    state.context.eventName = "push";
    state.github.rest.repos.getContent = ok({
      type: "file",
      encoding: "base64",
      content: Buffer.from("version = '2.15.1'").toString("base64"),
    });
    await automation.tagMain(state);
    assert.equal(state.github.rest.git.getRef.mock.callCount(), 0);
    assert.equal(state.github.rest.git.createRef.mock.callCount(), 0);
  });
});

test("falha ao ler o build anterior interrompe a criação da tag", async () => {
  await project(async () => {
    const state = api();
    state.context.eventName = "push";
    state.github.rest.repos.getContent = ok({ type: "dir" });
    await assert.rejects(automation.tagMain(state), /commit anterior/);
    assert.equal(state.github.rest.git.createRef.mock.callCount(), 0);
  });
});

test("reexecução não duplica tags e nunca move uma tag existente", async () => {
  await project(async () => {
    const state = api();
    state.github.rest.git.getRef = ok({
      object: { type: "tag", sha: "annotated" },
    });
    state.github.rest.git.getTag = ok({
      object: { type: "commit", sha: "new-commit" },
    });
    await automation.tagMain(state);
    assert.equal(state.github.rest.git.createRef.mock.callCount(), 0);
    state.github.rest.git.getRef = ok({
      object: { type: "commit", sha: "other-commit" },
    });
    await assert.rejects(automation.tagMain(state), /outro commit/);
  });
});

test("release publica notas da tag e atualiza o bloco em vez de duplicar a publicação", async () => {
  await project(async () => {
    const state = api();
    await assert.rejects(
      automation.publishRelease(state, "v2.15.0"),
      /não corresponde/,
    );
    await automation.publishRelease(state, "v2.15.1");
    const created =
      state.github.rest.repos.createRelease.mock.calls[0].arguments[0];
    assert.equal(created.tag_name, "v2.15.1");
    assert.ok(created.body.includes(NOTES));
    state.github.rest.repos.getReleaseByTag = ok({
      id: 8,
      body: `${created.body}\n\nNota manual`,
    });
    await automation.publishRelease(state, "v2.15.1");
    assert.equal(state.github.rest.repos.createRelease.mock.callCount(), 1);
    assert.match(
      state.github.rest.repos.updateRelease.mock.calls[0].arguments[0].body,
      /Nota manual$/,
    );
  });
});

test("republicação de versão antiga usa os arquivos da tag, não a versão atual", async () => {
  await project(async () => {
    fs.mkdirSync("tagged-source");
    fs.writeFileSync("tagged-source/build.gradle", "version = '2.15.0'\n");
    fs.writeFileSync("tagged-source/CHANGELOG.md", CHANGELOG);
    const state = api();

    await automation.publishRelease(state, "v2.15.0", "tagged-source");

    const input =
      state.github.rest.repos.createRelease.mock.calls[0].arguments[0];
    assert.equal(input.tag_name, "v2.15.0");
    assert.ok(input.body.includes("Versão anterior."));
    assert.ok(!input.body.includes(NOTES));
  });
});

test("sync manual sem PR de origem usa changelog e não cria PR sem diferença", async () => {
  await project(async () => {
    const state = api();
    await automation.syncDevelop(state);
    const input = state.github.rest.pulls.create.mock.calls[0].arguments[0];
    assert.equal(input.head, "main");
    assert.equal(input.base, "develop");
    assert.ok(input.body.includes(NOTES));
    assert.ok(!input.body.includes("undefined"));
    state.github.rest.repos.compareCommitsWithBasehead = ok({ ahead_by: 0 });
    await automation.syncDevelop(state);
    assert.equal(state.github.rest.pulls.create.mock.callCount(), 1);
  });
});

test("erros de permissão não são tratados como label ou release já existentes", async () => {
  await project(async () => {
    const state = api();
    const forbidden = async () => {
      throw Object.assign(new Error("Forbidden"), { status: 403 });
    };
    state.github.rest.issues.getLabel = forbidden;
    await assert.rejects(
      automation.createBranchPR(state, "hotfix"),
      /Forbidden/,
    );
    state.github.rest.repos.getReleaseByTag = forbidden;
    await assert.rejects(
      automation.publishRelease(state, "v2.15.1"),
      /Forbidden/,
    );
    assert.equal(state.github.rest.issues.createLabel.mock.callCount(), 0);
    assert.equal(state.github.rest.repos.createRelease.mock.callCount(), 0);
  });
});
