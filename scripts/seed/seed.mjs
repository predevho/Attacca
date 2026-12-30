#!/usr/bin/env node
/**
 * 데모용 시드 데이터를 실제 API로 넣는다.
 *
 *   PERFORMER_PW=<연주자 계정 비밀번호> node scripts/seed/seed.mjs [--base ...] [--dry]
 *
 * 연주자 계정은 먼저 화면에서 직접 가입해 둔다. 가입에는 이메일로 받은 번호와 본인의 약관 동의가 필요해
 * 스크립트가 대신할 수 없다.
 *
 * SQL로 직접 INSERT 하지 않고 API를 쓴다. 검증·권한·파일 저장 같은 규칙을 그대로
 * 통과해야 실제 화면에서 제대로 보이기 때문이다. SQL로 밀어 넣으면 규칙을 어긴
 * 데이터가 들어가도 모른 채 지나간다.
 *
 * 여러 번 돌려도 안전하다 — 이미 있는 것은 건너뛴다.
 *
 * **어드민 계정을 쓰지 않는다.** 시드를 돌리자고 권한이 큰 계정을 새로 만들지 않는다.
 * 그래서 어드민이 필요한 공지 등록은 이 스크립트 밖에 있고, 문안만 data.json 에 남겨 둔다.
 */

import { readFile } from 'node:fs/promises';
import { basename, dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = join(HERE, '..', '..');
const RESOURCE = join(ROOT, 'resource');

const args = process.argv.slice(2);
const BASE = valueOf('--base') ?? 'https://api.attacca.site';
const DRY = args.includes('--dry');

function valueOf(flag) {
  const i = args.indexOf(flag);
  return i >= 0 ? args[i + 1] : undefined;
}

function need(name) {
  const v = process.env[name];
  if (!v) {
    console.error(`환경변수 ${name} 이 필요하다.`);
    process.exit(1);
  }
  return v;
}

// --- API 얇은 래퍼 -----------------------------------------------------------
// BE는 { success, data, error } 로 감싸 돌려준다. 실패는 조용히 넘기지 않는다.
async function api(path, { method = 'GET', token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body) headers['Content-Type'] = 'application/json';

  const res = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });

  const text = await res.text();
  let json;
  try { json = JSON.parse(text); } catch { json = null; }
  return { status: res.status, ok: res.ok, json, raw: text };
}

function fail(what, r) {
  const code = r.json?.error?.resultCode ?? r.status;
  const msg = r.json?.error?.message ?? r.raw?.slice(0, 200);
  throw new Error(`${what} 실패 [${code}] ${msg}`);
}

async function login(loginId, password) {
  const r = await api('/api/auth/login', { method: 'POST', body: { loginId, password } });
  if (!r.ok) fail(`로그인(${loginId})`, r);
  return r.json.data.accessToken;
}

/**
 * 파일을 저장소에 직접 올리고 업로드 번호를 돌려준다. 화면과 같은 순서다(시작 → PUT → 확인).
 * 파일은 저작권과 초상권 때문에 저장소에 없다. 이 PC에 없으면 null이다.
 */
async function uploadImage(token, filename) {
  let bytes;
  try { bytes = await readFile(join(RESOURCE, filename)); } catch { return null; }
  const started = await api('/api/v1/uploads', {
    method: 'POST', token, body: { name: basename(filename), contentType: 'image/jpeg', size: bytes.length },
  });
  if (!started.ok) fail('업로드 시작', started);
  const { uploadId, url, headers } = started.json.data;
  const put = await fetch(url, { method: 'PUT', headers, body: bytes });
  if (!put.ok) throw new Error(`파일 올리기 실패 [${put.status}]`);
  const done = await api(`/api/v1/uploads/${uploadId}/complete`, { method: 'POST', token });
  if (!done.ok) fail('업로드 확인', done);
  return uploadId;
}

// --- 본편 -------------------------------------------------------------------
async function main() {
  const PERFORMER_PW = need('PERFORMER_PW');

  const data = JSON.parse(await readFile(join(HERE, 'data.json'), 'utf8'));
  console.log(`대상: ${BASE}${DRY ? '  (dry run — 쓰지 않는다)' : ''}`);

  if (DRY) {
    console.log(`공연 ${data.performances.length}건 준비됨.`);
    return;
  }

  // 1. 연주자 계정으로 로그인하고 프로필을 채운다
  const p = data.performer;
  const performerToken = await login(p.loginId, PERFORMER_PW);

  const profile = await api('/api/members/me/profile', {
    method: 'PUT', token: performerToken,
    body: { instruments: p.instruments, bio: p.bio },
  });
  if (!profile.ok) fail('프로필 수정', profile);
  console.log('  프로필 저장');

  // 2. 공연 — 제목이 같은 것이 이미 있으면 건너뛴다
  const titles = new Set();
  for (const scope of ['PAST', 'UPCOMING']) {
    for (let cursor = ''; cursor !== null;) {
      const page = await api(`/api/v1/public/performances?scope=${scope}&size=50${cursor}`);
      if (!page.ok) fail('공연 목록', page);
      page.json.data.items.forEach((x) => titles.add(x.title));
      const next = page.json.data.nextCursor;
      cursor = next ? `&cursor=${encodeURIComponent(next)}` : null;
    }
  }

  for (const perf of data.performances) {
    if (titles.has(perf.title)) {
      console.log(`  공연 "${perf.title}": 이미 있음`);
      continue;
    }
    const r = await api('/api/v1/performances', {
      method: 'POST', token: performerToken,
      body: {
        title: perf.title, description: perf.description, performedAt: perf.performedAt,
        venue: perf.venue, program: perf.program,
        ticketInfo: perf.ticketInfo, ticketUrl: perf.ticketUrl ?? null,
      },
    });
    if (!r.ok) fail(`공연 등록 "${perf.title}"`, r);
    const id = r.json.data.id;
    let posterNote = '';
    if (perf.poster) {
      const uploadId = await uploadImage(performerToken, perf.poster);
      const put = uploadId && await api(`/api/v1/performances/${id}/poster`, {
        method: 'PUT', token: performerToken, body: { uploadId },
      });
      if (put && !put.ok) fail('포스터 등록', put);
      posterNote = put ? ' + 포스터' : ` (포스터 파일 없음: resource/${perf.poster})`;
    }
    console.log(`  공연 "${perf.title}" 등록${posterNote}`);
  }

  // 공지는 이 스크립트가 넣지 않는다.
  //
  // 공지 등록은 어드민 전용인데, 시드를 위해 어드민 계정을 새로 만들지 않기로 했다.
  // 문안은 data.json 의 notices 에 남겨 뒀으니 어드민이 화면에서 옮겨 쓰면 된다.
  console.log(`\n시드 완료. (공지 ${data.notices.length}건은 어드민이 화면에서 직접 등록 — data.json 참고)`);
}

main().catch((e) => {
  console.error(`\n오류: ${e.message}`);
  process.exit(1);
});
