-- 탈퇴를 신청한 시각과 신청 번호. 7일이 지나면 개인정보를 지우고 둘 다 비운다.
-- 신청 번호는 취소했다가 다시 신청했을 때 앞 신청의 취소 티켓을 가려내는 데 쓴다.
alter table member
    add column withdrawal_requested_at timestamp(6),
    add column withdrawal_id varchar(36),
    add constraint ck_member_withdrawal check (
        (withdrawal_requested_at is null) = (withdrawal_id is null)
        and (deleted_at is null or withdrawal_requested_at is null));

create index idx_member_withdrawal_requested on member (withdrawal_requested_at)
    where withdrawal_requested_at is not null;
