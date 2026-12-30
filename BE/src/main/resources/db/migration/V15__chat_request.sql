-- 1:1 메시지 요청. 처음 연락하는 회원의 첫 메시지는 받는 사람이 수락해야 대화가 된다.
alter table chat_room add column request_status varchar(10) not null default 'OPEN'
    constraint ck_chat_room_request_status check (request_status in ('NEW', 'PENDING', 'DECLINED', 'OPEN'));
alter table chat_room alter column request_status drop default;
-- 수락하거나 거절할 회원. 기다리는 중이거나 거절했을 때만 있다.
alter table chat_room add column request_to bigint;
-- 이미 나눈 대화는 수락한 것으로 본다. 메시지가 없는 1:1은 첫 메시지를 보낼 때 정한다.
update chat_room r set request_status = 'NEW'
    where r.type = 'DIRECT' and not exists (select 1 from chat_message m where m.room_id = r.id);
alter table chat_room add constraint ck_chat_room_request check (
    (request_to is not null) = (request_status in ('PENDING', 'DECLINED'))
    and (type = 'DIRECT' or request_status = 'OPEN'));
create index idx_chat_room_request on chat_room (request_to, last_message_at desc, id desc) where request_status = 'PENDING';
