-- 공고와 지원 목록은 만든 시각을 커서로 이어 읽는다. 시각이 없는 행은 목록에 나오지 않으므로 저장하지 못하게 한다.
alter table recruitment_posting alter column created_at set not null;
alter table recruitment_application alter column created_at set not null;
