const fs = require("node:fs");
const path = require("node:path");

const START = "<!-- t1000:changelog:start -->";
const END = "<!-- t1000:changelog:end -->";
const VERSION_PATTERN = /^version\s*=\s*['"](\d+\.\d+\.\d+)['"]\s*$/m;

function appVersion(source = fs.readFileSync("build.gradle", "utf8")) {
  const match = source.match(VERSION_PATTERN);
  if (!match) throw new Error("Versão X.Y.Z não encontrada em build.gradle.");
  return match[1];
}

function releaseNotes(
  version,
  changelog = fs.readFileSync("CHANGELOG.md", "utf8"),
) {
  const lines = changelog.split(/\r?\n/);
  const first = lines.findIndex((line) => line.startsWith(`## [${version}]`));
  if (first === -1)
    throw new Error(`CHANGELOG.md não contém a versão ${version}.`);
  const rest = lines.slice(first + 1);
  const next = rest.findIndex((line) => line.startsWith("## "));
  const notes = (next === -1 ? rest : rest.slice(0, next)).join("\n").trim();
  if (!notes || !/^[-*] \S/m.test(notes)) {
    throw new Error(`A seção ${version} do changelog não contém alterações.`);
  }
  return notes;
}

function managedBody(existing, notes) {
  const block = `${START}\n${notes}\n${END}`;
  const start = existing.indexOf(START);
  const end = existing.indexOf(END);
  if (start === -1 && end === -1)
    return `${existing.trim()}\n\n${block}`.trim();
  if (
    start === -1 ||
    end < start ||
    existing.includes(START, start + START.length)
  ) {
    throw new Error(
      "Marcadores do changelog inválidos; corrija o corpo antes de atualizar.",
    );
  }
  return existing.slice(0, start) + block + existing.slice(end + END.length);
}

async function findOrNull(request) {
  try {
    return (await request()).data;
  } catch (error) {
    if (error.status !== 404) throw error;
    return null;
  }
}

async function ensureLabel(github, repo, name) {
  const label = await findOrNull(() =>
    github.rest.issues.getLabel({ ...repo, name }),
  );
  if (!label) {
    await github.rest.issues.createLabel({
      ...repo,
      name,
      color: { release: "0052cc", hotfix: "b60205", sync: "0e8a16" }[name],
    });
  }
}

async function upsertPR(
  { github, context, core },
  { head, base, title, description, notes, label },
) {
  const repo = context.repo;
  await ensureLabel(github, repo, label);
  const { data: existing } = await github.rest.pulls.list({
    ...repo,
    head: `${repo.owner}:${head}`,
    base,
    state: "open",
    per_page: 1,
  });
  let pr = existing[0];
  if (pr) {
    const body = managedBody(pr.body || "", notes);
    if (body !== pr.body) {
      await github.rest.pulls.update({ ...repo, pull_number: pr.number, body });
    }
    await github.rest.issues.addLabels({
      ...repo,
      issue_number: pr.number,
      labels: [label],
    });
  } else {
    const checklist =
      "## Checklist\n\n- [ ] Revisão aprovada\n- [ ] CI verde\n- [ ] Como testar revisado";
    const body = managedBody(`${description}\n\n${checklist}`, notes);
    ({ data: pr } = await github.rest.pulls.create({
      ...repo,
      head,
      base,
      title,
      body,
    }));
    await github.rest.issues.addLabels({
      ...repo,
      issue_number: pr.number,
      labels: [label],
    });
  }
  core.notice(`PR ${head} → ${base}: ${pr.html_url}`);
}

function addClosingIssues(prs, commitSha, issues, seen) {
  for (const pr of prs) {
    if (
      !pr.merged_at ||
      seen.has(pr.number) ||
      pr.merge_commit_sha !== commitSha
    )
      continue;
    seen.add(pr.number);
    for (const match of (pr.body || "").matchAll(
      /\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\s+#([1-9]\d*)\b/gi,
    )) {
      issues.add(Number(match[1]));
    }
  }
}

async function closingIssues(github, repo, head) {
  const issues = new Set();
  const seen = new Set();
  for (let page = 1; ; page++) {
    const { data } = await github.rest.repos.compareCommitsWithBasehead({
      ...repo,
      basehead: `main...${head}`,
      per_page: 100,
      page,
    });
    for (const commit of data.commits) {
      const prs = await github.paginate(
        github.rest.repos.listPullRequestsAssociatedWithCommit,
        {
          ...repo,
          commit_sha: commit.sha,
          per_page: 100,
        },
      );
      addClosingIssues(prs, commit.sha, issues, seen);
    }
    if (data.commits.length < 100) break;
  }
  return [...issues]
    .sort((a, b) => a - b)
    .map((number) => `Closes #${number}`)
    .join("\n");
}

async function createBranchPR(api, kind) {
  const head = api.context.ref.replace(/^refs\/heads\//, "");
  const version = appVersion();
  let notes = releaseNotes(version);
  if (kind === "release") {
    if (
      !/^release\/v?\d+\.\d+\.\d+$/.test(head) ||
      head.replace(/^release\/v?/, "") !== version
    ) {
      throw new Error(
        `A branch de release deve corresponder à versão ${version} do build.`,
      );
    }
    const issues = await closingIssues(api.github, api.context.repo, head);
    if (issues) notes += `\n\n### Issues resolvidas\n\n${issues}`;
  } else if (kind !== "hotfix" || !head.startsWith("hotfix/")) {
    throw new Error(
      "Selecione uma branch release/* ou hotfix/* compatível com o workflow.",
    );
  }
  await upsertPR(api, {
    head,
    base: "main",
    title:
      kind === "release"
        ? `chore: release v${version}`
        : `fix: ${head.slice(7)} (v${version})`,
    description: `## Descrição\n\n${kind === "release" ? "Release" : "Hotfix"} **v${version}**, a partir de \`${head}\`.`,
    notes: `## Alterações — v${version}\n\n${notes}`,
    label: kind,
  });
}

async function tagMain({ github, context, core }) {
  const version = appVersion();
  if (context.eventName === "push") {
    const { data: previous } = await github.rest.repos.getContent({
      ...context.repo,
      path: "build.gradle",
      ref: context.payload.before,
    });
    if (previous.type !== "file" || previous.encoding !== "base64") {
      throw new Error("Não foi possível ler build.gradle no commit anterior.");
    }
    if (
      appVersion(Buffer.from(previous.content, "base64").toString("utf8")) ===
      version
    ) {
      core.notice(`Versão ${version} inalterada; nenhuma tag será criada.`);
      return;
    }
  }
  releaseNotes(version);
  const tag = `v${version}`;
  const existing = await findOrNull(() =>
    github.rest.git.getRef({ ...context.repo, ref: `tags/${tag}` }),
  );
  if (existing) {
    let target = existing.object;
    while (target.type === "tag") {
      target = (
        await github.rest.git.getTag({ ...context.repo, tag_sha: target.sha })
      ).data.object;
    }
    if (target.sha !== context.sha)
      throw new Error(`A tag ${tag} já aponta para outro commit.`);
    core.notice(`Tag ${tag} já existe neste commit.`);
    return;
  }
  await github.rest.git.createRef({
    ...context.repo,
    ref: `refs/tags/${tag}`,
    sha: context.sha,
  });
  core.notice(
    `Tag ${tag} criada; Release e Docker serão acionados pelo push da tag.`,
  );
}

async function publishRelease({ github, context, core }, tag, sourceDir = ".") {
  const version = appVersion(
    fs.readFileSync(path.join(sourceDir, "build.gradle"), "utf8"),
  );
  if (tag !== `v${version}`)
    throw new Error(`Tag ${tag} não corresponde à versão ${version} do build.`);
  const notes = releaseNotes(
    version,
    fs.readFileSync(path.join(sourceDir, "CHANGELOG.md"), "utf8"),
  );
  const existing = await findOrNull(() =>
    github.rest.repos.getReleaseByTag({ ...context.repo, tag }),
  );
  const body = managedBody(existing?.body || "", notes);
  if (existing) {
    await github.rest.repos.updateRelease({
      ...context.repo,
      release_id: existing.id,
      body,
    });
  } else {
    await github.rest.repos.createRelease({
      ...context.repo,
      tag_name: tag,
      name: `Release ${tag}`,
      body,
      draft: false,
      prerelease: false,
    });
  }
  core.notice(`Release ${tag} atualizada a partir do changelog.`);
}

async function syncDevelop(api) {
  const { data } = await api.github.rest.repos.compareCommitsWithBasehead({
    ...api.context.repo,
    basehead: "develop...main",
  });
  if (data.ahead_by === 0) {
    api.core.notice("develop já contém todos os commits de main.");
    return;
  }
  const version = appVersion();
  await upsertPR(api, {
    head: "main",
    base: "develop",
    title: "chore: sync main into develop",
    description:
      "## Descrição\n\nSincronização de `main` para `develop`. Revise eventuais conflitos antes do merge.",
    notes: `## Alterações — v${version}\n\n${releaseNotes(version)}`,
    label: "sync",
  });
}

module.exports = {
  appVersion,
  releaseNotes,
  managedBody,
  closingIssues,
  createBranchPR,
  tagMain,
  publishRelease,
  syncDevelop,
};
