-- 인증 연주자가 프로필 공개에 동의한 시각과 문서 버전. 관리자가 직접 지정했으면 본인이 동의할 때까지 비어 있다.
-- 승인할 때의 닉네임은 나중에 이름을 바꿔도 누구를 인증했는지 알 수 있게 남긴다.
alter table verification_application
    add column public_consented_at timestamp(6),
    add column public_consent_version varchar(20),
    add column approved_nickname varchar(255),
    add constraint ck_verification_application_public_consent check (
        (public_consented_at is null) = (public_consent_version is null));
