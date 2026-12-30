-- 증빙으로 낸 계정이 신청자의 것인지 확인하는 코드. 심사 중에만 있고, 처리하면 지운다.
alter table verification_application add column ownership_code varchar(19);
alter table verification_application add column ownership_code_expires_at timestamp(6);
alter table verification_application add constraint ck_verification_application_code check (
    (ownership_code is null) = (ownership_code_expires_at is null)
    and (ownership_code is null or status = 'PENDING'));
-- 승인하거나 지정할 때 관리자가 무엇을 확인했는지. 신청자에게는 보여 주지 않는다.
alter table verification_application add column checked_evidence varchar(500);
