-- 브라우저가 저장소에 직접 올리는 동안의 상태를 더한다. 다 올리고 확인을 마치면 TEMPORARY가 된다.
alter table file_metadata drop constraint ck_file_metadata_state;
alter table file_metadata add constraint ck_file_metadata_state
    check (state in ('UPLOADING', 'TEMPORARY', 'ATTACHED', 'DELETING'));

-- 회원마다 올려만 두고 쓰지 않은 파일을 센다.
create index idx_file_metadata_unused on file_metadata (uploader_id) where state in ('UPLOADING', 'TEMPORARY');
