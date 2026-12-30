/**
 * 목록에서 상세를 보고 돌아왔을 때 보던 위치를 되살리기 위한 기록.
 *
 * 방문 기록 한 칸마다 하나씩, 이 탭 안에만 저장한다. 칸을 구분하는 키는 브라우저의 Navigation API가 준다.
 * Next도 history.state를 쓰므로 거기에 우리 키를 끼워 넣지 않는다. API가 없는 브라우저는 위치만 되살리지 않는다.
 */
export type ListReturn = {
  /** 조건이 담긴 목록 주소. 같은 칸이라도 조건이 다르면 쓰지 않는다. */
  href: string;
  id: number;
  /** 누를 때 그 줄이 화면 위에서 떨어져 있던 거리(px). */
  top: number;
  /** 그 줄이 사라졌을 때 대신 맞출 이웃. 가까운 순서. */
  neighbors: number[];
  /** 누를 때 불러와 둔 항목 수. 돌아와서 얼마나 다시 읽을지 정한다. */
  count: number;
  savedAt: number;
};

type HistoryEntry = { key: string; url: string | null; index: number };
type NavigationApi = { currentEntry: HistoryEntry | null; entries: () => HistoryEntry[] };

const PREFIX = 'list-return:';
const MAX_AGE = 30 * 60 * 1000;
const NEIGHBORS = 3;

function navigationApi(): NavigationApi | undefined {
  return (window as unknown as { navigation?: NavigationApi }).navigation;
}

/** 가까운 순서의 이웃 id. 같은 거리면 다음 항목이 먼저다. */
export function neighborsOf(ids: number[], id: number): number[] {
  const at = ids.indexOf(id);
  return Array.from({ length: NEIGHBORS }, (_, i) => [ids[at + i + 1], ids[at - i - 1]]).flat().filter((v) => v !== undefined);
}

export function saveListReturn(record: Omit<ListReturn, 'savedAt'>): void {
  const key = navigationApi()?.currentEntry?.key;
  if (!key) return;
  try {
    sessionStorage.setItem(PREFIX + key, JSON.stringify({ ...record, savedAt: Date.now() }));
  } catch {
    // 저장소가 막혀 있거나 가득 찼다. 위치를 되살리지 못할 뿐이다.
  }
}

/** 지금 방문 기록 칸에 남긴 기록을 꺼내고 지운다. */
export function takeListReturn(href: string): ListReturn | null {
  const key = navigationApi()?.currentEntry?.key;
  if (!key) return null;
  try {
    const saved = sessionStorage.getItem(PREFIX + key);
    if (!saved) return null;
    sessionStorage.removeItem(PREFIX + key);
    const record = JSON.parse(saved) as ListReturn;
    return record.href === href && Date.now() - record.savedAt < MAX_AGE ? record : null;
  } catch {
    return null;
  }
}

/** 바로 앞 방문 기록이 이 사이트의 화면인가. */
export function cameFromSite(): boolean {
  return previousUrl()?.origin === location.origin;
}

/** 바로 앞 방문 기록이 이 경로의 화면인가. 그렇다면 뒤로 가야 조건과 위치가 그대로 남는다. */
export function cameFrom(pathname: string): boolean {
  return previousUrl()?.pathname === pathname;
}

function previousUrl(): URL | null {
  const navigation = navigationApi();
  const current = navigation?.currentEntry;
  if (!navigation || !current) return null;
  const previous = navigation.entries()[current.index - 1];
  return previous?.url ? new URL(previous.url) : null;
}
