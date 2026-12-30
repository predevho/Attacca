-- 보내는 기기가 메시지마다 붙이는 번호. 답을 못 받아 다시 보내도 한 번만 저장된다. 그 전에 쓴 메시지는 비어 있다.
alter table chat_message add column client_message_id uuid;
create unique index uk_chat_message_client on chat_message (sender_id, client_message_id)
    where client_message_id is not null;
