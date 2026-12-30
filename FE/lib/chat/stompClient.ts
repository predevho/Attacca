import { Client, type IMessage, type StompConfig, type StompSubscription } from '@stomp/stompjs';
import { getBff } from '@/lib/api';
import type { ChatMessage } from '@/lib/chat/types';

const WS_URL = process.env.NEXT_PUBLIC_BE_WS_URL ?? 'ws://localhost:8080/ws';

const RECONNECT_DELAY_MS = 3000;

export type ChatSocketHandlers = {
  onConnect?: () => void;
  onError?: (msg: string) => void;
  /** 로그인이 끝났거나(401) 계정이 바뀌어(409) 다시 연결하지 않는다. */
  onStopped?: (status: number) => void;
};

export type ChatSocket = {
  connect: (handlers?: ChatSocketHandlers) => void;
  subscribeRoom: (roomId: number, onMessage: (m: ChatMessage) => void) => () => void;
  disconnect: () => void;
};

/**
 * 테스트 전용 훅이 추가된 StompConfig.
 * beforeConnect가 비동기로 갱신한 connectHeaders를 테스트에서 검증할 수 있도록
 * 게터 함수를 config에 함께 실어 보낸다. 런타임 동작에는 영향이 없다.
 */
type ChatStompConfig = StompConfig & { __clientHeaders?: () => string };

/** 방 하나에 대한 구독 요청. 실제 STOMP 구독(sub)은 연결된 뒤에야 생긴다. */
type RoomSubscription = {
  roomId: number;
  onMessage: (m: ChatMessage) => void;
  sub: StompSubscription | null;
};

/** 채팅 실시간 수신. `account`는 화면이 알고 있는 회원 번호로, 다른 회원의 토큰으로 연결되는 것을 막는다. */
export function createChatSocket(account: number): ChatSocket {
  let client: Client | null = null;
  // 구독 요청 목록. STOMP는 CONNECTED 프레임 전에 구독할 수 없고,
  // 재연결하면 서버측 구독도 사라지므로 연결될 때마다 이 목록으로 다시 건다.
  const rooms: RoomSubscription[] = [];

  /** 연결돼 있고 아직 구독 전이면 실제 STOMP 구독을 건다. */
  function bind(room: RoomSubscription) {
    if (!client?.connected || room.sub) return;
    room.sub = client.subscribe(`/topic/rooms.${room.roomId}`, (msg: IMessage) => {
      const data = JSON.parse(msg.body);
      // 실 메시지는 숫자 id를 가진다. typing 등 비메시지 프레임은 무시.
      if (data && typeof data.id === 'number') room.onMessage(data as ChatMessage);
    });
  }

  function connect(handlers?: ChatSocketHandlers) {
    const c = new Client({
      brokerURL: WS_URL,
      reconnectDelay: RECONNECT_DELAY_MS,
      // 여기서 예외를 던지면 stompjs가 다시 연결하기를 멈춘다. 토큰을 받을 때까지 직접 되풀이한다.
      beforeConnect: async () => {
        while (client === c) {
          const res = await getBff<{ token: string }>('/api/bff/chat/ws-token', account);
          if (client !== c) return;
          if (res.ok && res.data?.token) {
            c.connectHeaders = { Authorization: `Bearer ${res.data.token}` };
            return;
          }
          if (res.status === 401 || res.status === 409) {
            disconnect();
            handlers?.onStopped?.(res.status);
            return;
          }
          handlers?.onError?.('실시간 연결 오류');
          await new Promise((resolve) => setTimeout(resolve, RECONNECT_DELAY_MS));
        }
      },
      onConnect: () => {
        // 재연결이면 이전 구독 핸들은 무효다. 초기화 후 다시 건다.
        rooms.forEach((room) => { room.sub = null; bind(room); });
        handlers?.onConnect?.();
      },
      onStompError: (frame) => handlers?.onError?.(frame.headers['message'] ?? '실시간 연결 오류'),
      // 서버가 끊은 경우. 로그인이 끝나 끊겼으면(코드 4001) 다시 연결하려고 토큰을 받을 때 401로 알게 된다.
      onWebSocketClose: () => { if (client === c) handlers?.onError?.('실시간 연결이 끊겼습니다'); },
      onWebSocketError: () => handlers?.onError?.('실시간 연결 오류'),
      // 테스트 훅: beforeConnect가 갱신한 헤더를 검증할 수 있게 노출(런타임 무해).
      __clientHeaders: () => c.connectHeaders?.Authorization ?? '',
    } as ChatStompConfig);
    client = c;
    c.activate();
  }

  function subscribeRoom(roomId: number, onMessage: (m: ChatMessage) => void): () => void {
    const room: RoomSubscription = { roomId, onMessage, sub: null };
    rooms.push(room);
    bind(room); // 이미 연결돼 있으면 즉시, 아니면 onConnect에서 걸린다.
    return () => {
      room.sub?.unsubscribe();
      room.sub = null;
      const i = rooms.indexOf(room);
      if (i >= 0) rooms.splice(i, 1);
    };
  }

  function disconnect() {
    client?.deactivate();
    client = null;
    rooms.length = 0;
  }

  return { connect, subscribeRoom, disconnect };
}
