# geo-workbench-backend 작업 지침

[geo-workbench 허브 지침](https://github.com/jsb3182/gis_search_retry_2/blob/main/AGENTS.md)의 공통 규칙과 모듈 명세를 따른다. 로컬 허브에서는 `..\AGENTS.md`를 먼저 읽는다.

- 이 저장소는 독립적으로 관리한다. Phase 1은 기본 설정만 작성하고 모듈 구현은 Phase 2에서 진행한다.
- 문서, 코드 주석, 커밋 메시지, 작업 보고는 한국어로 작성한다. 테스트를 먼저 작성하고 빌드·테스트는 조용한 옵션으로 실행한다.
- 브이월드와 연속지적도 원본 좌표는 해외 서버나 GPU로 보내지 않는다. API 키, 토큰, DB 비밀번호는 코드와 Git에서 제외한다.
- 단계 종료 시 `$ponytail:ponytail-review`로 검토하고 변경 사항과 검증 결과를 5줄 이내로 보고한 뒤 멈춘다.

## 데이터 저장 원칙

- `E:\geo_ai_data`는 데이터 전용이다. `datasets`에는 학습·평가용 JSONL, `cache`에는 모델 캐시, `outputs`에는 학습 체크포인트와 어댑터 가중치, `geocoder_db`에는 geocoder-kr DB만 둔다.
- 이 경로에는 Git 저장소, 소스 코드, 초기화·수집·학습 스크립트, 가상환경, 설정 파일, 인증 정보, 로그, 빌드 결과물을 두지 않는다. 데이터는 Git에 추가하지 않는다.
- 초기화 스크립트는 `geo-workbench-ai/scripts/init-data.ps1`에서 관리한다. Windows PowerShell 또는 PowerShell에서 실행하고 같은 세션에서 학습·수집 작업을 시작한다. E:를 사용할 수 없으면 다른 경로에 데이터를 쓰지 말고 중단한다.

## Phase 2 구현 범위

- Java 17 + eGovFrame Boot 5.0.1 + JTS(`STRtree`, `GeometrySnapper`) + GeoTools.
- ① `geocoder-kr` + `geocoder.gimi9.com` 기능 통합 API: 단건/배치(CSV·Excel) 지오코딩, 리버스 지오코딩, GPS 좌표계 변환(`4326↔5186↔3857`), 주소 정규화 (`GeocoderPort` 어댑터).
- ② 브이월드 인기 레이어(`LP_PA_CBND_BUBUN`, `LT_C_UQ111~114`, `LT_C_UD801`, `LT_C_SPBD`, 행정경계) 1,000건 페이징 병합 → SHP(`.zip`, `CP949`+`.cpg`), GPKG, CSV(`UTF-8-BOM`, 중심점+WKT) 변환 및 좌표계 재투영.
- ③ 비정형 지번 파서(생략 부번 `4-1~30, -35~76`, `산1-6`, `~~`/`～`, 건물명 혼재 → 19자리 PNU 정규화).
- ④ 대용량 기준 DB 국소 스냅·토폴로지 검사기: 선택 폴리곤 BBOX + `0.5m`만 JTS `STRtree` 또는 PostGIS `ST_DWithin`으로 국소 로딩(0.1초 이내) → 미세 중첩, 미세 틈새(Sliver), 정점 불일치(`0.05m`), 기준 경계 일치율(%) 검사 + `[기준선 고정 스냅]`/`[공유 경계 동기화]` Diff 미리보기.
- ⑤ 지도 클릭 컨텍스트(`lon`, `lat`, `zoom`, `selected_pnu`, `bbox`) 기반 Evidence JSON 조립 → OpenAI 호환 LLM(로컬 Ollama 또는 클라우드 최적화 모델) 브리핑 + 검수(`/api/reviews`)·오답 신고(`/api/feedback`) + PostGIS `ST_AsMVT()` 벡터 타일 엔드포인트 + `/api/health`(`SELECT 1`).
