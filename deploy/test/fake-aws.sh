#!/usr/bin/env bash
# 시험용. Parameter Store 대신 파일의 내용을 답한다.
cat "${FAKE_PARAMETERS:?}"
