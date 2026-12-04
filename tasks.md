# tasks.md 鈥?浠诲姟鎷嗚В

| 椤?| 鍐呭 |
|---|---|
| 椤圭洰 | 浜т笟鏁版嵁搴撲笌浜烘墠闇€姹傞娴嬬郴缁?|
| 鐗堟湰 | v0.5锛?026-12-03锛岀櫥褰曢〉鍝佺墝鍖栦笌浠ｇ悊淇锛孴053/T054 宸蹭氦浠橈級 |
| 鐘舵€?| 鎵ц涓紙T001鈥揟054 宸插畬鎴愶紱B1 宸茶鍐筹細鎸夊疄鐜版媶鍏ㄩ噺锛?|
| 杈撳叆 | `spec.md` v0.5銆乣plan.md` v0.5銆乣db-design.md` v0.4銆乣constitution.md`銆乣AGENTS.md`銆乣docs/api-contract.md`銆乣docs/prompts/ai-business-prompts.md` |
| 鎵ц | 鐢?`code-execute` 鎸?`TASK_ID` 鍖洪棿鎵ц锛堝 `T001鈥揟011`锛?|

## 0. 鍓嶇疆棰勬鎶ュ憡

| 椤?| 缁撹 |
|---|---|
| 鏁版嵁瑙勬ā | 棣栨湡 13,464 鏉★紙鏅鸿仈鎷涜仒鏁版嵁搴?2024锛?3,464 琛?脳 19 鍒楋紝2024-03-28锝?9-29锛涗紒涓?1,931銆佸矖浣?8,769锛夛紱棰勬祴娣卞害 1鈥? 骞村勾搴?|
| 涓€鑷存€?| spec 27 鏉?AC 涓?plan 搂5 鐨?27 鏉℃槧灏勪竴涓€瀵瑰簲锛?8 寮犺〃瑕嗙洊 5 涓湇鍔′笌 4 涓?schema锛屾棤瀛ゅ効琛紱plan 涓?db-design 鏃犲啿绐併€?*B1 宸茶鍐?*锛氶鐗堝惈瀹炵幇锛宍spec.md` ASM-01 宸叉敼涓恒€屽凡瑁佸喅銆?|
| 鎶€鏈爤 | Java 8銆丼pring Boot 2.7.18銆丼pring Cloud Alibaba 2021.0.5.0銆丱penFeign銆丯acos 2.2.x銆乆XL-Job 2.4锛堥鐗堜笉寮?MQ锛屽紓姝ヨ蛋 DB 浠诲姟琛級銆丮yBatis 3.5.13銆丮ySQL 8.0/InnoDB/utf8mb4銆丗lyway 9銆丒asyExcel 3.3.5銆乀estcontainers 1.19锛沄ue 3.4銆乀ypeScript 5.3銆乂ite 5銆丳inia 2銆丯ode 18 |
| 宸ヤ綔鐩綍 | 椤圭洰鏍圭洰褰?`F:\dsh\AI瀹炶`锛涗笅鏂囨枃浠惰矾寰勫潎鐩稿璇ョ洰褰?|
| 鍓嶅悗绔竟鐣?| 鍚庣 `backend/` 澶氭ā鍧楋紙`common`銆乣gateway`銆乣system-service`銆乣data-service`銆乣ai-service`銆乣curriculum-service`銆乣contract-test`锛夛紝Java 鍖呮牴 `cn.njuit.<svc>`锛涘墠绔?`frontend/`锛涘叡浜绾?`docs/api/contract.json`锛涘墠绔?Mock 鐩綍鏆傚畾 `frontend/src/mocks/`锛?*寰呯‘璁?*锛?|
| 鏁版嵁搴撹惤鍦?| 姣忔湇鍔¤嚜甯﹁縼绉伙細`backend/<svc>-service/src/main/resources/db/migration/`锛涙寜 schema 鎷?V1鈥揤6锛圴1 data 01鈥?5銆乂2 data 06鈥?0/13鈥?4/27鈥?0/38銆乂3 ai 11鈥?2/15鈥?0銆乂4 curriculum 21鈥?6銆乂5 system 31鈥?6銆乂6 system 37锛夛紱瑙掕壊/鏉冮檺鍒濆绉嶅瓙鏁版嵁 db-design 鏈鐩栵紙**寰呯‘璁?*锛岃 搂10锛?|

## 1. 闃舵涓庨噷绋嬬

| Phase | 鍐呭 | 閲岀▼纰?|
|---|---|---|
| 1 | 澶氭ā鍧楅鏋躲€? 涓縼绉汇€佸叕鍏辩害鏉?| M1 鍩哄骇 |
| 2 | 棰嗗煙妯″瀷涓庤鍒欐祴璇?| M1鈥揗2 |
| 3 | 搴旂敤灞備笌鍚庣涓婚摼璺紙鍚湇鍔￠棿璋冪敤锛?| M2鈥揗5 鍚庣閮ㄥ垎 |
| 4 | 鍓嶇 API 灞備笌 Store | 鍚勯〉闈㈠墠缃?|
| 5 | 鍓嶇椤甸潰涓庝氦浜?| M2鈥揗5 鍓嶇閮ㄥ垎 |
| 6 | 鑱旇皟銆佹潈闄愩€佸绾﹁ˉ寮?| M4鈥揗6 鏀跺彛 |
| 7 | E2E銆佸彲瑙傛祴鎬с€佸彂甯冩鏌?| M6 鍙戝竷鍓?|

## 2. Phase 1 鈥?鍩虹楠ㄦ灦涓庡叕鍏辩害鏉?
- [x] **T001** `[ARCH-D1]` `[Phase 1]` `[Size: S]` `[闈濼DD]` 寤虹珛鍚庣鐖?POM锛堝妯″潡鑱氬悎锛変笌 Java 8 缂栬瘧鍩虹嚎锛岀粺涓€澹版槑渚濊禆鐗堟湰銆?  - **鏂囦欢**锛歚backend/pom.xml`
  - **渚濊禆**锛氭棤
  - **楠岃瘉**锛歚mvn -q -N validate` 閫€鍑虹爜 0锛沗mvn -q -N help:evaluate -Dexpression=project.packaging -q -DforceStdout` 杈撳嚭 `pom`锛沗mvn -q -N help:evaluate -Dexpression=maven.compiler.source -q -DforceStdout` 杈撳嚭 `1.8`
  - **瀹屾垚鍒ゆ嵁**锛歮odules 鍚?`common`銆乣gateway`銆乣system-service`銆乣data-service`銆乣ai-service`銆乣curriculum-service`銆乣contract-test`锛沝ependencyManagement 鍥哄畾 Boot 2.7.18銆丼CA 2021.0.5.0銆丮yBatis 3.5.13銆丗lyway 9銆丒asyExcel 3.3.5銆乀estcontainers 1.19锛屼笌 `constitution.md` 鎶€鏈熀绾块€愰」涓€鑷?  - **鏉ユ簮**锛歚plan.md#2 鏈嶅姟鍒掑垎`銆乣constitution.md#鎶€鏈熀绾縛

- [x] **T002** `[ARCH-D1]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 寤虹珛 `common` 鍏叡妯″潡锛氱粺涓€鍝嶅簲銆侀敊璇爜銆乀raceId銆佸璁″鎴风鎺ュ彛銆佸箓绛夋敞瑙ｃ€侀€氱敤鍊煎璞°€?  - **鏂囦欢**锛歚backend/common/pom.xml`銆乣backend/common/src/main/java/cn/njuit/common/web/ApiResponse.java`銆乣backend/common/src/main/java/cn/njuit/common/web/ErrorCode.java`銆乣backend/common/src/main/java/cn/njuit/common/web/GlobalExceptionHandler.java`銆乣backend/common/src/main/java/cn/njuit/common/web/TraceIdFilter.java`銆乣backend/common/src/main/java/cn/njuit/common/audit/AuditClient.java`銆乣backend/common/src/main/java/cn/njuit/common/idempotency/Idempotent.java`銆乣backend/common/src/main/java/cn/njuit/common/domain/RegionCode.java`
  - **渚濊禆**锛歍001
  - **楠岃瘉**锛歚mvn -q -pl common -am test` 閫氳繃锛涙瀯閫犱笉瀛樺湪璺緞璇锋眰锛岄敊璇綋涓?`{code,message,data,traceId}`锛涜姹傛湭甯?`X-Trace-Id` 鏃惰嚜鍔ㄧ敓鎴愬苟鍦ㄥ搷搴斿ご鍥炲啓
  - **瀹屾垚鍒ゆ嵁**锛? 椤硅兘鍔涘彲琚?5 涓湇鍔″鐢紱`common` 涓嶄緷璧栦换浣曚笟鍔℃湇鍔℃ā鍧?  - **鏉ユ簮**锛歚plan.md#2 鏈嶅姟鍒掑垎`銆乣docs/api-contract.md#3 閿欒鐮乣

- [x] **T003** `[ARCH-D1]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 寤虹珛 `gateway` 楠ㄦ灦锛氳矾鐢便€丣WT 楠岀銆乀raceId 閫忎紶銆侀檺娴併€?  - **鏂囦欢**锛歚backend/gateway/pom.xml`銆乣backend/gateway/src/main/java/cn/njuit/gateway/GatewayApplication.java`銆乣backend/gateway/src/main/java/cn/njuit/gateway/config/RouteConfig.java`銆乣backend/gateway/src/main/java/cn/njuit/gateway/filter/JwtAuthFilter.java`銆乣backend/gateway/src/main/java/cn/njuit/gateway/filter/TraceIdRelayFilter.java`銆乣backend/gateway/src/main/resources/application.yml`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛?080 鍚姩涓?`/actuator/health` 涓?`UP`锛涙棤 token 璁块棶 `/api/v1/records` 杩斿洖 401 缁熶竴閿欒浣擄紱甯?token 鏃惰浆鍙戣嚦 `data-service` 涓?`X-Trace-Id` 鍘熸牱閫忎紶
  - **瀹屾垚鍒ゆ嵁**锛氳矾鐢卞墠缂€涓?`docs/api-contract.md#1` 涓€鑷达紙`/records`銆乣/skills`銆乣/sources`銆乣/batches`銆乣/stats`銆乣/proposals`鈫抎ata锛沗/extract`銆乣/forecast`銆乣/alerts`鈫抋i锛沗/courses`銆乣/cases`鈫抍urriculum锛沗/auth`銆乣/users`銆乣/audit`銆乣/reviews`鈫抯ystem锛?  - **鏉ユ簮**锛歚plan.md#2 鏈嶅姟鍒掑垎`銆乣docs/api-contract.md#1`

- [x] **T004** `[ARCH-D2]` `[TABLE-01]`鈥揱[TABLE-05]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 缂栧啓 `data-service` V1 杩佺Щ锛氭暟鎹簮銆佹壒娆°€佷紒涓氥€佸矖浣嶃€佹嫑鑱橀渶姹傘€?  - **鏂囦欢**锛歚backend/data-service/src/main/resources/db/migration/V1__source_masterdata.sql`
  - **渚濊禆**锛歍001
  - **楠岃瘉**锛歚data_db` 绌哄簱鎵ц杩佺Щ鎴愬姛锛涚己 `source_id` 鐨勪紒涓氳 `CONSTRAINT-03` 鎷掔粷锛涢噸澶?`source_code` 琚?`CONSTRAINT-14` 鎷掔粷锛沗INDEX-01`鈥揱INDEX-09` 瀛樺湪
  - **瀹屾垚鍒ゆ嵁**锛? 寮犺〃涓?`db-design.md#TABLE-01..05` 閫愬瓧娈典竴鑷达紝鍚壒娆?`file_hash` 鍒楋紙INV-08锛?  - **鏉ユ簮**锛歚db-design.md#TABLE-01..05`銆乣db-design.md#4.1`

- [x] **T005** `[ARCH-D2]` `[TABLE-06]`鈥揱[TABLE-10]`銆乣[TABLE-13]`鈥揱[TABLE-14]`銆乣[TABLE-27]`鈥揱[TABLE-30]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 缂栧啓 `data-service` V2 杩佺Щ锛氭妧鑳姐€佸埆鍚嶃€佸矖浣嶆妧鑳借姹傘€佺増鏈€佽川閲忛棶棰樸€佺粺璁″揩鐓?缁撴灉銆佽皟鏁村缓璁笌渚濇嵁/璇勫/椤圭洰銆?  - **鏂囦欢**锛歚backend/data-service/src/main/resources/db/migration/V2__skill_analysis_proposal.sql`
  - **渚濊禆**锛歍004
  - **楠岃瘉**锛氳縼绉绘垚鍔燂紱`job_skill.stat_eligible` 涓虹敓鎴愬垪涓旈殢 `review_status` 鍙樺寲锛沗CONSTRAINT-17/18/26` 鐢熸晥
  - **瀹屾垚鍒ゆ嵁**锛?3 寮犺〃涓?`db-design.md` 瀵瑰簲绔犺妭涓€鑷达紱`import_batch(source_id, file_hash)` 鍞竴閿氨浣嶏紙INV-08锛?  - **鏉ユ簮**锛歚db-design.md#6.1`銆乣db-design.md#4.1`

- [x] **T006** `[ARCH-D2]` `[TABLE-11]`鈥揱[TABLE-12]`銆乣[TABLE-15]`鈥揱[TABLE-20]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 缂栧啓 `ai-service` V3 杩佺Щ锛氭娊鍙栦换鍔?缁撴灉銆侀娴嬫ā鍨?蹇収/杈撳叆搴忓垪/缁撴灉/棰勮/璇勪及銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/resources/db/migration/V3__extract_forecast.sql`
  - **渚濊禆**锛歍001
  - **楠岃瘉**锛氳縼绉绘垚鍔燂紱`CONSTRAINT-24` 鎷掔粷 `value` 瓒呭嚭鍖洪棿锛沗CONSTRAINT-25` 鎷掔粷 `horizon_years=0`
  - **瀹屾垚鍒ゆ嵁**锛? 寮犺〃涓?`db-design.md` 涓€鑷达紱璺?schema 寮曠敤鍒椾笉寤哄閿?  - **鏉ユ簮**锛歚db-design.md#6.1`銆乣db-design.md#4.1`

- [x] **T007** `[ARCH-D2]` `[TABLE-21]`鈥揱[TABLE-26]` `[Phase 1]` `[Size: M]` `[闈濼DD]` 缂栧啓 `curriculum-service` V4 杩佺Щ锛氳绋嬨€佺煡璇嗙偣銆佽绋?鐭ヨ瘑鐐广€佹妧鑳?鐭ヨ瘑鐐广€佹渚嬭祫婧愬強鍏宠仈銆?  - **鏂囦欢**锛歚backend/curriculum-service/src/main/resources/db/migration/V4__curriculum.sql`
  - **渚濊禆**锛歍001
  - **楠岃瘉**锛氳縼绉绘垚鍔燂紱`CONSTRAINT-11` 澶栭敭鐢熸晥锛沗INDEX-38` 鎸夊緟纭涓嶅垱寤猴紙TBD-04锛?  - **瀹屾垚鍒ゆ嵁**锛? 寮犺〃涓?`db-design.md` 涓€鑷?  - **鏉ユ簮**锛歚db-design.md#6.1`銆乣db-design.md#4.1`

- [x] **T008** `[ARCH-D2]` `[TABLE-31]`鈥揱[TABLE-37]` `[Phase 1]` `[Size: M]` 缂栧啓 `system-service` V5/V6 杩佺Щ涓庡叏搴撹縼绉绘牎楠屾祴璇曪紙Testcontainers 璧?4 涓?schema锛夈€?  - **鏂囦欢**锛歚backend/system-service/src/main/resources/db/migration/V5__system_core.sql`銆乣backend/system-service/src/main/resources/db/migration/V6__review_request.sql`銆乣backend/system-service/src/test/java/cn/njuit/system/migration/MigrationConstraintTest.java`锛堝疄鐜拌惤鍦?system-service锛屽洜娴嬭瘯渚濊禆 Flyway 涓?Testcontainers锛宑ommon 妯″潡涓嶅紩鍏ヨ繖涓ら」锛沄5 鏂囦欢鍚嶅彇 `system_core`锛屽唴瀹瑰惈瑙掕壊涓庡璁′袱閮ㄥ垎锛?  - **渚濊禆**锛歍004鈥揟007
  - **楠岃瘉**锛? 涓?schema 鍏ㄩ噺閲嶆斁鎴愬姛锛涘 `audit_log` UPDATE/DELETE 琚?`CONSTRAINT-28` 浠?SQLSTATE 45000 鎷掔粷锛沗record_version` 鏀瑰垹琚?`CONSTRAINT-29` 鎷掔粷锛沗ck_review_not_self`锛圕ONSTRAINT-33锛夋嫆缁濆彂璧蜂汉鑷
  - **瀹屾垚鍒ゆ嵁**锛?8 寮犺〃鍏ㄩ儴琚柇瑷€瀛樺湪锛涜Е鍙戝櫒涓庡鏍哥害鏉熷悇鏈夊弽渚嬫柇瑷€
  - **鏉ユ簮**锛歚db-design.md#7 瀹屾暣鎬х害鏉焋銆乣plan.md#5 娴嬭瘯涓庨獙鏀禶

- [x] **T009** `[ARCH-D1]` `[Phase 1]` `[Size: S]` `[闈濼DD]` 寤虹珛鍓嶇鑴氭墜鏋讹紙渚濊禆銆佹瀯寤恒€佽矾鐢便€佸叆鍙ｃ€丄xios 瀹㈡埛绔鏋讹級銆?  - **鏂囦欢**锛歚frontend/package.json`銆乣frontend/vite.config.ts`銆乣frontend/tsconfig.json`銆乣frontend/src/main.ts`銆乣frontend/src/router/index.ts`銆乣frontend/src/api/client.ts`
  - **渚濊禆**锛氭棤 `[P]`
  - **楠岃瘉**锛歚pnpm install && pnpm build` 閫氳繃锛沗/api` 浠ｇ悊鎸囧悜 gateway 8080
  - **瀹屾垚鍒ゆ嵁**锛氭瀯寤轰骇鐗╃敓鎴愶紝璺敱楠ㄦ灦鍙闂紝`VITE_API_BASE_URL` 缂虹渷鏃舵姤閿?  - **鏉ユ簮**锛歚plan.md#3 鍓嶅悗绔竟鐣宍銆乣docs/api-contract.md#1`

## 3. Phase 2 鈥?棰嗗煙妯″瀷涓庨鍩熸祴璇?
- [x] **T010** `[AC-02]` `[Phase 2]` `[Size: S]` 缂栧啓鏉ユ簮鎺堟潈鍑嗗叆瑙勫垯鐨勫崟鍏冩祴璇曪紙宸叉巿鏉?鏈巿鏉?鎺堟潈杩囨湡/澶辨晥锛夈€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/domain/ingest/SourceAuthorizationPolicyTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛? 鏉＄敤渚嬪悇鑷柇瑷€鎷掔粷/鏀捐涓庨敊璇爜 `SOURCE_NOT_AUTHORIZED`
  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-02 鐨勩€屼笉浜х敓姝ｅ紡鏁版嵁銆嶅墠缃潯浠讹紙绛栫暐杩斿洖鎷掔粷鍘熷洜锛?  - **鏉ユ簮**锛歚spec.md#REQ-01, AC-02`銆乣plan.md#4 浜嬪姟`

- [x] **T011** `[AC-02]` `[Phase 2]` `[Size: S]` 瀹炵幇 `SourceAuthorizationPolicy` 閫氳繃 T010銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/domain/ingest/SourceAuthorizationPolicy.java`銆乣backend/data-service/src/main/java/cn/njuit/data/domain/ingest/DataSource.java`
  - **渚濊禆**锛歍010
  - **楠岃瘉**锛歚mvn -q -Dtest=SourceAuthorizationPolicyTest test` 閫氳繃
  - **瀹屾垚鍒ゆ嵁**锛氱瓥鐣ヤ负绾鍩熺被锛屼笉渚濊禆 Spring/JDBC锛涘垽瀹氳緭鍏ヤ粎涓烘潵婧愮姸鎬佷笌鏈夋晥鏈?  - **鏉ユ簮**锛歚spec.md#AC-02`銆乣plan.md#2 渚濊禆瑙勫垯`

- [x] **T012** `[AC-03]` `[AC-04]` `[Phase 2]` `[Size: S]` 缂栧啓鍘婚噸閿笌缂哄け瀛楁绛栫暐鐨勫崟鍏冩祴璇曪紙鍚屾簮鍖归厤銆佽法婧愪笉鍚堝苟銆佹妧鑳借姹傜己澶便€佹枃鏈繃鐭級銆?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/domain/ingest/DedupAndMissingPolicyTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛氳嚦灏?5 鏉＄敤渚嬶紱鏂█鍘婚噸閿懡涓?鏈懡涓笌銆屽緟琛ュ叏銆嶆爣璁?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-03 鐨勫悎骞跺垽瀹氫笌 AC-04 鐨勬帓闄ょ粺璁℃爣璁?  - **鏉ユ簮**锛歚spec.md#REQ-02, AC-03, AC-04`銆乣db-design.md#TABLE-08`

- [x] **T013** `[AC-03]` `[AC-04]` `[Phase 2]` `[Size: M]` 瀹炵幇 `DedupPolicy` 涓?`MissingFieldPolicy` 閫氳繃 T012銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/domain/ingest/DedupPolicy.java`銆乣backend/data-service/src/main/java/cn/njuit/data/domain/ingest/MissingFieldPolicy.java`銆乣backend/data-service/src/main/java/cn/njuit/data/domain/masterdata/RecordMerger.java`
  - **渚濊禆**锛歍012
  - **楠岃瘉**锛歍012 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬幓閲嶉敭涓?`db-design.md#CONSTRAINT-16/18` 涓€鑷达紱鍚堝苟鍙繑鍥炲彉鏇撮泦锛屼笉鐩存帴钀藉簱
  - **鏉ユ簮**锛歚spec.md#AC-03, AC-04`銆乣db-design.md#INDEX-07/13`

- [x] **T014** `[AC-07]` `[AC-09]` `[Phase 2]` `[Size: S]` 缂栧啓瀛楁鍒嗙骇涓庣敓鏁堢瓥鐣ユ祴璇曪紙鍏抽敭瀛楁鏈鏍搞€佷綆椋庨櫓杈鹃槇鍊笺€佷綆椋庨櫓鏈揪闃堝€笺€佷汉宸ュ鏍镐紭鍏堜簬缃俊搴︼級銆?  - **鏂囦欢**锛歚backend/ai-service/src/test/java/cn/njuit/ai/domain/extract/EligibilityPolicyTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛氳〃椹卞姩 5 鏉＄敤渚嬶紝鏂█ `stat_eligible` 鐪熷€?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-07 鍒嗙骇杈撳嚭涓?AC-09 缃俊搴?妯″瀷鐗堟湰璁板綍瑕佹眰
  - **鏉ユ簮**锛歚spec.md#REQ-04, AC-07, AC-09`銆乣db-design.md#CONSTRAINT-26`

- [x] **T015** `[AC-07]` `[AC-09]` `[Phase 2]` `[Size: M]` 瀹炵幇 `FieldRiskClassifier` 涓?`EligibilityPolicy` 閫氳繃 T014銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/FieldRiskClassifier.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/EligibilityPolicy.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/RiskLevel.java`
  - **渚濊禆**锛歍014
  - **楠岃瘉**锛歍014 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬垎绾ф竻鍗曚粠閰嶇疆璇诲彇锛圱BD-05 鏈畾锛夛紝闃堝€兼潵鑷厤缃紙TBD-06锛?  - **鏉ユ簮**锛歚spec.md#AC-07, AC-09`銆乣plan.md#1 B4/B5`

- [x] **T016** `[AC-13]` `[AC-14]` `[Phase 2]` `[Size: S]` 缂栧啓棰勬祴闂ㄧ涓庣粨鏋滄瀯閫犳祴璇曪紙鏍锋湰鍏呰冻銆佹牱鏈笉瓒炽€佸尯闂村寘鍚偣鍊笺€佹柟娉曡鏄庣己澶憋級銆?  - **鏂囦欢**锛歚backend/ai-service/src/test/java/cn/njuit/ai/domain/forecast/ForecastGateTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛氭柇瑷€鏍锋湰涓嶈冻鏃惰繑鍥?`INSUFFICIENT_SAMPLE` 涓斾笉浜у嚭纭畾鎬ф暟鍊?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-13 杈撳嚭瀹屾暣鎬х害鏉熶笌 AC-14 鏁版嵁涓嶈冻澶勭悊
  - **鏉ユ簮**锛歚spec.md#REQ-07, AC-13, AC-14`銆乣db-design.md#CONSTRAINT-24`

- [x] **T017** `[AC-13]` `[AC-14]` `[Phase 2]` `[Size: M]` 瀹炵幇 `ForecastGate` 涓?`ForecastResultFactory` 閫氳繃 T016銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/ForecastGate.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/ForecastResultFactory.java`銆乣backend/common/src/main/java/cn/njuit/common/domain/ForecastHorizon.java`
  - **渚濊禆**锛歍016
  - **楠岃瘉**锛歍016 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬尯闂存牎楠屽湪鏋勯€犳椂鍗宠Е鍙戯紙fail-fast锛夛紝涓嶄緷璧栨暟鎹簱 CHECK 鍏滃簳
  - **鏉ユ簮**锛歚spec.md#AC-13, AC-14`銆乣plan.md#4 Fail-Fast`

- [x] **T018** `[AC-15]` `[AC-18]` `[Phase 2]` `[Size: S]` 缂栧啓棰勮瑙ｉ噴瀛楁涓庡缓璁緷鎹摼鏍￠獙鐨勬祴璇曪紙瀵硅薄/鏂瑰悜/骞呭害/渚濇嵁銆佲墺4 椤广€佷緷鎹负绌猴級銆?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/domain/proposal/TraceabilityTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛氭柇瑷€棰勮鍥涜绱犻綈鍏ㄣ€佸缓璁笉瓒?4 椤规垨渚濇嵁涓虹┖鏃舵嫆缁濆彂甯?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-15 鍙В閲婁笌 AC-18 鍙拷婧?  - **鏉ユ簮**锛歚spec.md#REQ-08, REQ-11, AC-15, AC-18`

- [x] **T019** `[AC-15]` `[AC-18]` `[Phase 2]` `[Size: M]` 瀹炵幇 `AlertFactory` 涓?`ProposalTraceabilityChecker` 閫氳繃 T018銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/AlertFactory.java`銆乣backend/data-service/src/main/java/cn/njuit/data/domain/proposal/ProposalTraceabilityChecker.java`
  - **渚濊禆**锛歍018
  - **楠岃瘉**锛歍018 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氫緷鎹摼瑕佹眰鑷冲皯鍏宠仈 1 鏉＄粺璁℃垨棰勬祴缁撴灉锛屼笖寮曠敤鍙В鏋?  - **鏉ユ簮**锛歚spec.md#AC-15, AC-18`銆乣db-design.md#TABLE-28`

- [x] **T020** `[AC-12]` `[Phase 2]` `[Size: S]` 缂栧啓鍊煎璞′笌鍖哄煙鐩綍娴嬭瘯锛堝尯鍩熺紪鐮佸悎娉曟€с€佸勾搴︽牸寮忋€佺疆淇″害杈圭晫 0/1锛夈€?  - **鏂囦欢**锛歚backend/common/src/test/java/cn/njuit/common/domain/common/ValueObjectTest.java`
  - **渚濊禆**锛歍002
  - **楠岃瘉**锛氶潪娉曞尯鍩熺爜銆侀潪娉曞勾搴︺€佺疆淇″害 -0.1 / 1.1 鍧囪鎷掔粷
  - **瀹屾垚鍒ゆ嵁**锛氬€煎璞′笉鍙彉涓旀瀯閫犲嵆鏍￠獙
  - **鏉ユ簮**锛歚spec.md#AC-12`銆乣plan.md#2 鍏抽敭鎶借薄`

- [x] **T021** `[AC-12]` `[Phase 2]` `[Size: S]` 瀹炵幇 `RegionCode`銆乣AcademicYear`銆乣Confidence` 涓?`RegionCatalog` 閫氳繃 T020銆?  - **鏂囦欢**锛歚backend/common/src/main/java/cn/njuit/common/domain/RegionCode.java`銆乣backend/common/src/main/java/cn/njuit/common/domain/AcademicYear.java`銆乣backend/common/src/main/java/cn/njuit/common/domain/Confidence.java`銆乣backend/common/src/main/java/cn/njuit/common/domain/RegionCatalog.java`
  - **渚濊禆**锛歍020
  - **楠岃瘉**锛歍020 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬尯鍩熺洰褰曡鐩栨睙鑻?娴欐睙/涓婃捣/瀹夊窘鐪佺骇涓庡湴甯傜骇缂栫爜
  - **鏉ユ簮**锛歚plan.md#2 鍏抽敭鎶借薄`銆乣spec.md#AC-12`

## 4. Phase 3 鈥?搴旂敤灞備笌鍚庣涓婚摼璺?
- [x] **T022** `[AC-01]` `[Phase 3]` `[Size: M]` 缂栧啓瀵煎叆鎻愪氦/鏍￠獙/纭鍏ュ簱鐨勯泦鎴愭祴璇曪紙鍚湭鎺堟潈鏁存壒鎷掔粷銆侀潪娉曡褰曟暣鎵瑰洖婊氥€佸崐鎵逛笉鍏ュ簱锛夈€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/ingest/ImportConfirmTest.java`
  - **渚濊禆**锛歍011, T013, T003
  - **楠岃瘉**锛歚mvn -q -Dtest=ImportConfirmTest test` 鍏ㄧ豢锛涙柇瑷€鎵规銆佽拷婧瓧娈点€佹棤鍗婃垚鍝佹暟鎹?  - **瀹屾垚鍒ゆ嵁**锛欰C-01 涓夋潯杩芥函瀛楁锛堟潵婧?鎵规/鏃堕棿/鎿嶄綔浜猴級鍧囨湁鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-01, AC-01`銆乣db-design.md#TABLE-02`

- [x] **T023** `[AC-01]` `[Phase 3]` `[Size: M]` 瀹炵幇鏉ユ簮涓庡鍏ョ殑 Controller銆佸簲鐢ㄦ湇鍔′笌 Mapper 閫氳繃 T022銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/interfaces/web/SourceController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ImportController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/DataSourceMapper.java`銆乣backend/data-service/src/main/resources/mapper/DataSourceMapper.xml`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/ImportBatchMapper.java`銆乣backend/data-service/src/main/resources/mapper/ImportBatchMapper.xml`
  - **渚濊禆**锛歍022
  - **楠岃瘉**锛歍022 鍏ㄧ豢锛沗/api/v1/imports` 濂戠害涓?`docs/api-contract.md#2` 涓€鑷?  - **瀹屾垚鍒ゆ嵁**锛氫簨鍔¤竟鐣屽湪搴旂敤鏈嶅姟灞傦紱Mapper 鏃犺嚜鎻愪氦
  - **鏉ユ簮**锛歚spec.md#AC-01`銆乣plan.md#2 渚濊禆瑙勫垯`銆乣docs/api-contract.md#2`

- [x] **T024** `[AC-05]` `[AC-06]` `[Phase 3]` `[Size: M]` 缂栧啓鍗曟潯婧簮鏌ヨ涓庤鐩栨柊鐗堟湰鐨勯泦鎴愭祴璇曘€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/masterdata/TraceAndVersionTest.java`
  - **渚濊禆**锛歍023
  - **楠岃瘉**锛氭柇瑷€璇︽儏杩斿洖鏉ユ簮/鎵规/鏃堕棿/鎿嶄綔浜猴紱瑕嗙洊鍚庢棫鐗堟湰鍙煡銆佸綋鍓嶇増鏈敮涓€
  - **瀹屾垚鍒ゆ嵁**锛歚record_version` 鍙拷鍔狅紙鏇存柊琚嫆锛変害鏈夋柇瑷€
  - **鏉ユ簮**锛歚spec.md#REQ-03, AC-05, AC-06`銆乣db-design.md#TABLE-09`

- [x] **T025** `[AC-05]` `[AC-06]` `[Phase 3]` `[Size: M]` 瀹炵幇婧簮鏌ヨ銆佺増鏈摼涓庤鐩栧啓鍏ラ€氳繃 T024銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/masterdata/RecordQueryService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/application/masterdata/RecordVersionService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/RecordController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/RecordVersionMapper.java`銆乣backend/data-service/src/main/resources/mapper/RecordVersionMapper.xml`
  - **渚濊禆**锛歍024
  - **楠岃瘉**锛歍024 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氳鐩栬蛋鍗曚簨鍔★紱鐗堟湰鍙风敱鏈嶅姟绔敓鎴愶紝涓嶆帴鍙楀鎴风浼犲叆
  - **鏉ユ簮**锛歚spec.md#AC-05, AC-06`銆乣db-design.md#CONSTRAINT-19/29`

- [x] **T026** `[AC-10]` `[AC-11]` `[Phase 3]` `[Size: M]` 缂栧啓鎶€鑳戒慨姝ｃ€佸悓涔夊悎骞朵笌寮曠敤杩佺Щ鐨勯泦鎴愭祴璇曘€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/masterdata/SkillMaintenanceTest.java`
  - **渚濊禆**锛歍025
  - **楠岃瘉**锛氭柇瑷€淇鐣欑棔锛堝巻鍙插€?淇浜猴級銆佸悎骞跺悗寮曠敤缁熶竴銆佸惊鐜悎骞惰鎷?  - **瀹屾垚鍒ゆ嵁**锛欰C-10 鐨勯噸绠楄Е鍙戜笌 AC-11 鐨勬槧灏勫悓姝ュ潎鏈夋柇瑷€
  - **鏉ユ簮**锛歚spec.md#REQ-05, AC-10, AC-11`銆乣db-design.md#INDEX-10/12`

- [x] **T027** `[AC-10]` `[AC-11]` `[Phase 3]` `[Size: M]` 瀹炵幇鎶€鑳戒慨姝ｃ€佸悎骞朵笌鍒悕缁存姢閫氳繃 T026銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/masterdata/SkillMaintenanceService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/SkillController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/SkillMapper.java`銆乣backend/data-service/src/main/resources/mapper/SkillMapper.xml`
  - **渚濊禆**锛歍026
  - **楠岃瘉**锛歍026 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬悎骞朵负鍗曚簨鍔★紝寮曠敤杩佺Щ涓庣増鏈褰曞悓鎻愪氦
  - **鏉ユ簮**锛歚spec.md#AC-10, AC-11`銆乣plan.md#4 浜嬪姟琛╜

- [x] **T028** `[AC-08]` `[Phase 3]` `[Size: M]` 缂栧啓鎶藉彇浠诲姟棰嗗彇銆佸鏍搁棬绂佷笌寰呭鏍镐笉璁＄粺璁＄殑闆嗘垚娴嬭瘯銆?  - **鏂囦欢**锛歚backend/ai-service/src/test/java/cn/njuit/ai/extract/ExtractReviewTest.java`
  - **渚濊禆**锛歍015, T023
  - **楠岃瘉**锛氭柇瑷€鎶藉彇浠诲姟鍘熷瓙棰嗗彇銆佸鏍稿悗 `stat_eligible` 缈昏浆銆佸緟澶嶆牳涓嶈繘鍏ョ儹搴︽煡璇?  - **瀹屾垚鍒ゆ嵁**锛欰C-08 鐨勩€屼笉杩涘叆姝ｅ紡鎶€鑳界粺璁°€嶆湁绔埌绔柇瑷€
  - **鏉ユ簮**锛歚spec.md#REQ-04, AC-08`銆乣db-design.md#INDEX-15/20`

- [x] **T029** `[AC-08]` `[Phase 3]` `[Size: M]` 瀹炵幇鎶藉彇浠诲姟銆佸鏍搁槦鍒椾笌缁撴灉鍐欏叆閫氳繃 T028銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractTaskService.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ReviewService.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/interfaces/web/ExtractController.java`锛堝師鍗″啓 data-service 璺緞锛涗换鍔¤〃鍦?ai_db锛屾敼鐢?ai-service 鏆撮湶鎺ュ彛锛岄伩鍏嶈法鏈嶅姟鐩磋繛鏁版嵁搴擄級銆乣backend/ai-service/src/main/java/cn/njuit/ai/interfaces/web/AiExceptionHandler.java`锛涘疄鐜扮敤 JdbcTemplate锛屾湭寤?ExtractTaskMapper
  - **渚濊禆**锛歍028
  - **楠岃瘉**锛歍028 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氫换鍔￠鍙栫敤鏉′欢鏇存柊锛圕AS锛夛紝骞跺彂浠呬竴涓?Worker 鎴愬姛
  - **鏉ユ簮**锛歚spec.md#AC-08`銆乣plan.md#1 D4`

- [x] **T030** `[ARCH-D5]` `[Phase 3]` `[Size: M]` 瀹炵幇 `AiGateway` HTTP 閫傞厤鍣ㄤ笌鍗曞疄渚?Worker锛堣秴鏃躲€侀噸璇曘€佸け璐ヨ浆浜哄伐闃熷垪锛夈€?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/domain/ai/AiGateway.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/ai/HttpAiGatewayAdapter.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractWorker.java`
  - **渚濊禆**锛歍029
  - **楠岃瘉**锛氱敤鏈湴 stub 鏈嶅姟妯℃嫙瓒呮椂涓?500锛涙柇瑷€浠诲姟缃?`QUEUED`銆乣job_skill` 鏃犲啓鍏ャ€佹棩蹇楀惈 traceId
  - **瀹屾垚鍒ゆ嵁**锛氱綉鍏充笉鍙敤鏃剁粷涓嶄骇鐢熶綆璐ㄩ噺鏁版嵁锛圧SK-03锛?  - **鏉ユ簮**锛歚plan.md#1 D5`銆乣spec.md#SCN-02 寮傚父鍦烘櫙`

- [x] **T031** `[AC-12]` `[Phase 3]` `[Size: M]` 缂栧啓鐑害/瓒嬪娍蹇収鐢熸垚涓庢暟鍊煎洖婧殑闆嗘垚娴嬭瘯銆?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/analysis/StatSnapshotTest.java`
  - **渚濊禆**锛歍021, T029
  - **楠岃瘉**锛氭柇瑷€鍚屽彛寰勯噸澶嶈姹傚懡涓棦鏈夊揩鐓с€佷换涓€鏁板€煎彲鍥炴函鍒版壒娆￠泦鍚?  - **瀹屾垚鍒ゆ嵁**锛欰C-12 鐨勫彲鍥炴函鎬ч€氳繃鎵规鍒楄〃鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-06, AC-12`銆乣db-design.md#TABLE-13/14`

- [x] **T032** `[AC-12]` `[Phase 3]` `[Size: M]` 瀹炵幇缁熻蹇収銆佽秼鍔夸笌鍏宠仈鏌ヨ閫氳繃 T031銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/analysis/StatService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/StatController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/StatMapper.java`銆乣backend/data-service/src/main/resources/mapper/StatMapper.xml`
  - **渚濊禆**锛歍031
  - **楠岃瘉**锛歍031 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氱粺璁?SQL 鍙 `stat_eligible=1` 鐨?`job_skill`
  - **鏉ユ簮**锛歚spec.md#AC-12`銆乣db-design.md#INDEX-14`

- [x] **T033** `[AC-13]` `[AC-16]` `[AC-15]` `[Phase 3]` `[Size: M]` 缂栧啓棰勬祴蹇収銆佸彂甯冦€佸绠椾笌棰勮鐢熸垚鐨勯泦鎴愭祴璇曘€?  - **鏂囦欢**锛歚backend/ai-service/src/test/java/cn/njuit/ai/forecast/ForecastPublishTest.java`
  - **渚濊禆**锛歍017, T019, T023
  - **楠岃瘉**锛氭柇瑷€鍙戝竷缁戝畾妯″瀷鐗堟湰涓庤緭鍏ュ揩鐓с€佸绠楀樊寮傚湪鍖洪棿鍐呫€侀璀﹀惈鍥涜绱?  - **瀹屾垚鍒ゆ嵁**锛欰C-13/16/15 鍧囨湁鏂█锛涙牱鏈笉瓒宠矾寰勬嫆缁濆彂甯?  - **鏉ユ簮**锛歚spec.md#AC-13, AC-15, AC-16`銆乣db-design.md#TABLE-16/18`

- [x] **T034** `[AC-13]` `[AC-16]` `[AC-15]` `[Phase 3]` `[Size: M]` 瀹炵幇棰勬祴鏈嶅姟锛堝揩鐓?璁＄畻/鍙戝竷/澶嶇畻/棰勮锛夐€氳繃 T033銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/application/forecast/ForecastService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ForecastController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/AlertController.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/persistence/ForecastMapper.java`銆乣backend/ai-service/src/main/resources/mapper/ForecastMapper.xml`
  - **渚濊禆**锛歍033
  - **楠岃瘉**锛歍033 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氶娴嬭緭鍏ュ簭鍒楄惤 `forecast_input_series`锛堢墿鐞嗗壇鏈級锛屽绠楀彧璇诲揩鐓?  - **鏉ユ簮**锛歚spec.md#AC-13/15/16`銆乣db-design.md#TABLE-17`

- [x] **T035** `[AC-17]` `[Phase 3]` `[Size: M]` 缂栧啓璇剧▼瑕嗙洊涓庣己鍙ｆ煡璇㈢殑闆嗘垚娴嬭瘯銆?  - **鏂囦欢**锛歚backend/curriculum-service/src/test/java/cn/njuit/curriculum/curriculum/CoverageTest.java`
  - **渚濊禆**锛歍025
  - **楠岃瘉**锛氭柇瑷€杩斿洖瑕嗙洊鐭ヨ瘑鐐广€佸搴斿矖浣嶆妧鑳姐€佹湭瑕嗙洊缂哄彛涓夌被鏁版嵁
  - **瀹屾垚鍒ゆ嵁**锛欰C-17 鐨勩€屾樉寮忔爣娉ㄧ己鍙ｃ€嶆湁鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-10, AC-17`銆乣db-design.md#TABLE-23/24`

- [x] **T036** `[AC-17]` `[Phase 3]` `[Size: M]` 瀹炵幇璇剧▼銆佺煡璇嗙偣涓庢槧灏勭淮鎶ら€氳繃 T035銆?  - **鏂囦欢**锛歚backend/curriculum-service/src/main/java/cn/njuit/curriculum/application/curriculum/CourseService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/CourseController.java`銆乣backend/curriculum-service/src/main/java/cn/njuit/curriculum/persistence/CourseMapper.java`銆乣backend/curriculum-service/src/main/resources/mapper/CourseMapper.xml`
  - **渚濊禆**锛歍035
  - **楠岃瘉**锛歍035 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氭槧灏勫彉鏇村啓 `record_version`锛岃绋嬩笅绾垮彧鏍囪澶辨晥
  - **鏉ユ簮**锛歚spec.md#AC-17`銆乣db-design.md#INDEX-30/31`

- [x] **T037** `[AC-19]` `[Phase 3]` `[Size: M]` 缂栧啓妗堜緥涓婁紶銆佸叧鑱旂煡璇嗙偣銆佹绱笌鐗堟湰鏌ヨ鐨勯泦鎴愭祴璇曘€?  - **鏂囦欢**锛歚backend/curriculum-service/src/test/java/cn/njuit/curriculum/curriculum/CaseResourceTest.java`
  - **渚濊禆**锛歍036
  - **楠岃瘉**锛氭柇瑷€鎸夋妧鑳界偣/璇剧▼鍙绱€佺増鏈彲鏌ャ€侀噸澶嶄笂浼犲鐞?  - **瀹屾垚鍒ゆ嵁**锛欰C-19 鐨勬绱笌鍏宠仈鏂█榻愬叏
  - **鏉ユ簮**锛歚spec.md#REQ-12, AC-19`銆乣db-design.md#TABLE-25/26`

- [x] **T038** `[AC-19]` `[Phase 3]` `[Size: M]` 瀹炵幇妗堜緥璧勬簮涓婁紶銆佹绱笌鐗堟湰閫氳繃 T037銆?  - **鏂囦欢**锛歚backend/curriculum-service/src/main/java/cn/njuit/curriculum/application/curriculum/CaseResourceService.java`銆乣backend/curriculum-service/src/main/java/cn/njuit/curriculum/interfaces/web/CaseController.java`銆乣backend/curriculum-service/src/main/java/cn/njuit/curriculum/storage/LocalFileStore.java`锛堝疄鏂藉亸宸細妗堜緥璧勬簮褰掑睘璇剧▼鍩燂紝钀?curriculum-service 鑰岄潪 data-service锛?  - **渚濊禆**锛歍037
  - **楠岃瘉**锛歍037 鍏ㄧ豢锛涗笂浼犺秴闄愯繑鍥?413
  - **瀹屾垚鍒ゆ嵁**锛氭枃浠跺彧瀛樻湰鍦板嵎锛岃矾寰勯槻绌胯秺锛涗笅杞芥牎楠屾潈闄?  - **鏉ユ簮**锛歚spec.md#AC-19`銆乣plan.md#2 FileStore`

- [x] **T039** `[AC-18]` `[Phase 3]` `[Size: M]` 缂栧啓骞村害寤鸿鐢熸垚銆佽瘎瀹′笌渚濇嵁閾捐繕鍘熺殑闆嗘垚娴嬭瘯銆?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/proposal/ProposalFlowTest.java`
  - **渚濊禆**锛歍019, T034, T036
  - **楠岃瘉**锛氭柇瑷€ 鈮? 椤广€佹瘡椤逛緷鎹彲杩樺師銆佽瘎瀹＄姸鎬佹満娴佽浆涓庡苟鍙戣瘎瀹?409
  - **瀹屾垚鍒ゆ嵁**锛欰C-18 鐨勩€屾瘡椤瑰彲杩芥函鍒版暟鎹笌棰勬祴銆嶆湁鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-11, AC-18`銆乣db-design.md#TABLE-27..29`

- [x] **T040** `[AC-18]` `[Phase 3]` `[Size: M]` 瀹炵幇寤鸿銆佷緷鎹€佽瘎瀹′笌椤圭洰娓呭崟鏈嶅姟閫氳繃 T039銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/proposal/ProposalService.java`銆乣backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ProposalController.java`銆乣backend/data-service/src/main/java/cn/njuit/data/persistence/ProposalMapper.java`銆乣backend/data-service/src/main/resources/mapper/ProposalMapper.xml`
  - **渚濊禆**锛歍039
  - **楠岃瘉**锛歍039 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氳瘎瀹＄敤鏉′欢鏇存柊锛涘缓璁姸鎬佹満涓嶅彲璺虫
  - **鏉ユ簮**锛歚spec.md#AC-18`銆乣plan.md#4 浜嬪姟琛╜

- [x] **T041** `[AC-21]` `[Phase 3]` `[Size: M]` 缂栧啓璁よ瘉銆佹潈闄愪笌瓒婃潈鎷掔粷鐨勯泦鎴愭祴璇曪紙浜旂被瑙掕壊鐭╅樀锛夈€?  - **鏂囦欢**锛歚backend/system-service/src/test/java/cn/njuit/system/system/AuthPermissionTest.java`
  - **渚濊禆**锛歍002, T007
  - **楠岃瘉**锛氭柇瑷€鏁欏笀璋冪敤瀵煎叆鎺ュ彛 403 涓斿璁＄暀鐥曘€佸璁″憳鍙銆佹潈闄愮紦瀛?5 鍒嗛挓鐢熸晥
  - **瀹屾垚鍒ゆ嵁**锛欰C-21 鐨勩€屾嫆缁濆苟璁板綍銆嶅弻鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-14, AC-21`銆乣plan.md#1 D3`

- [x] **T042** `[AC-21]` `[Phase 3]` `[Size: M]` 瀹炵幇 JWT 璁よ瘉銆佹柟娉曠骇鏉冮檺涓庢潈闄愮紦瀛橀€氳繃 T041銆?  - **鏂囦欢**锛歚backend/system-service/src/main/java/cn/njuit/system/application/system/AuthService.java`銆乣backend/gateway-service/src/main/java/cn/njuit/gateway/filter/JwtFilter.java`銆乣backend/system-service/src/main/java/cn/njuit/system/security/PermissionCache.java`銆乣backend/system-service/src/main/java/cn/njuit/system/application/system/CurrentUser.java`
  - **渚濊禆**锛歍041
  - **楠岃瘉**锛歍041 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氭潈闄愭潵婧?`sys_role_permission`锛涗笁鍛樺垎绔嬭鍒欏湪閴存潈灞傛樉寮忚〃杈?  - **鏉ユ簮**锛歚spec.md#AC-21`銆乣db-design.md#TABLE-33/35`

- [x] **T043** `[AC-20]` `[AC-22]` `[Phase 3]` `[Size: M]` 缂栧啓瀹¤鍐欏叆銆佸彧璇讳笉鍙敼涓庢姤琛ㄥ鍑虹殑闆嗘垚娴嬭瘯銆?  - **鏂囦欢**锛歚backend/system-service/src/test/java/cn/njuit/system/audit/AuditAndExportTest.java`
  - **渚濊禆**锛歍042, T007
  - **楠岃瘉**锛氭柇瑷€鏀瑰垹鏃ュ織琚嫆涓斿皾璇曡璁板綍锛坄CONSTRAINT-28`锛夈€佸鍑哄唴瀹逛笌鏃ュ織涓€鑷淬€佸鍑烘湰韬叆瀹¤
  - **瀹屾垚鍒ゆ嵁**锛欰C-20/AC-22 鍙岃鐩栵紝鍚璁″け璐ラ樆鏂富鎿嶄綔鐨?503 鏂█
  - **鏉ユ簮**锛歚spec.md#REQ-13, REQ-15, AC-20, AC-22`

- [x] **T044** `[AC-20]` `[AC-22]` `[Phase 3]` `[Size: M]` 瀹炵幇瀹¤鍒囬潰銆佸璁℃煡璇笌鎶ヨ〃瀵煎嚭閫氳繃 T043銆?  - **鏂囦欢**锛歚backend/system-service/src/main/java/cn/njuit/system/application/audit/AuditAspect.java`銆乣backend/system-service/src/main/java/cn/njuit/system/application/audit/AuditService.java`銆乣backend/system-service/src/main/java/cn/njuit/system/interfaces/web/AuditController.java`銆乣backend/system-service/src/main/java/cn/njuit/system/persistence/AuditMapper.java`銆乣backend/system-service/src/main/resources/mapper/AuditMapper.xml`
  - **渚濊禆**锛歍043
  - **楠岃瘉**锛歍043 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛氬璁″啓 `REQUIRES_NEW` 鐙珛浜嬪姟锛屽け璐ユ姏 `AUDIT_UNAVAILABLE` 骞跺洖婊氫富鎿嶄綔
  - **鏉ユ簮**锛歚spec.md#AC-20/22`銆乣plan.md#4 浜嬪姟琛╜

## 5. Phase 4 鈥?鍓嶇 API 鎺ュ叆灞?
- [x] **T045** `[ARCH-D1]` `[Phase 4]` `[Size: M]` 瀹炵幇鍓嶇 API 绫诲瀷銆佸鎴风灏佽涓庨敊璇槧灏勯鏋讹紙瀵归綈 `docs/api/contract.json`锛夈€?  - **鏂囦欢**锛歚frontend/src/types/api.ts`銆乣frontend/src/api/client.ts`銆乣frontend/src/api/errorMap.ts`銆乣frontend/src/utils/env.ts`
  - **渚濊禆**锛歍009, T023
  - **楠岃瘉**锛歚pnpm typecheck` 閫氳繃锛涗笌鏈嶅姟绔?DTO 瀛楁閫愪竴姣斿鏃犲樊寮?  - **瀹屾垚鍒ゆ嵁**锛氶敊璇爜鏄犲皠瑕嗙洊 `docs/api-contract.md#3` 鍏ㄩ儴涓氬姟鐮?  - **鏉ユ簮**锛歚plan.md#3 鑱斿姩绾︽潫`銆乣docs/api-contract.md#4`

- [x] **T046** `[AC-01]` `[AC-02]` `[Phase 4]` `[Size: S]` 缂栧啓瀵煎叆涓庢潵婧?Store 鐨勪氦浜掓祴璇曪紙Mock 鎴愬姛/422/403 涓夋€侊級銆?  - **鏂囦欢**锛歚frontend/src/stores/import.test.ts`
  - **渚濊禆**锛歍045
  - **楠岃瘉**锛歚pnpm test` 閫氳繃锛涙柇瑷€鍥涙€佷笌閿欒鏂囨
  - **瀹屾垚鍒ゆ嵁**锛欰C-01/AC-02 鐨勫墠绔敊璇矾寰勬湁鏂█
  - **鏉ユ簮**锛歚spec.md#AC-01, AC-02`銆乣plan.md#3 鐘舵€佺瓥鐣

- [x] **T047** `[AC-01]` `[AC-02]` `[Phase 4]` `[Size: S]` 瀹炵幇瀵煎叆涓庢潵婧?Store 閫氳繃 T046銆?  - **鏂囦欢**锛歚frontend/src/stores/import.ts`銆乣frontend/src/stores/source.ts`銆乣frontend/src/mocks/import.mock.ts`
  - **渚濊禆**锛歍046
  - **楠岃瘉**锛歍046 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛歋tore 涓嶅悜缁勪欢鎶涙湭澶勭悊寮傚父锛汳ock 涓庡绾︾被鍨嬩竴鑷?  - **鏉ユ簮**锛歚spec.md#AC-01/02`銆乣plan.md#3`

- [x] **T048** `[AC-05]` `[AC-08]` `[AC-13]` `[Phase 4]` `[Size: M]` 缂栧啓涓绘暟鎹€佸鏍搞€侀娴嬩笁绫?Store 鐨勬祴璇曞苟瀹炵幇銆?  - **鏂囦欢**锛歚frontend/src/stores/masterdata.test.ts`銆乣frontend/src/stores/review.test.ts`銆乣frontend/src/stores/forecast.test.ts`銆乣frontend/src/stores/masterdata.ts`銆乣frontend/src/stores/review.ts`銆乣frontend/src/stores/forecast.ts`銆乣frontend/src/mocks/masterdata.mock.ts`
  - **渚濊禆**锛歍047
  - **楠岃瘉**锛歚pnpm test` 閫氳繃锛涙柇瑷€鐗堟湰閾俱€佸鏍哥姸鎬併€侀娴嬪尯闂村睍绀哄瓧娈?  - **瀹屾垚鍒ゆ嵁**锛欰C-05/08/13 灞曠ず瀛楁鍦ㄥ墠绔被鍨嬩腑鍙┖鎬ф纭?  - **鏉ユ簮**锛歚spec.md#AC-05/08/13`銆乣plan.md#3`

## 6. Phase 5 鈥?鍓嶇椤甸潰涓庝氦浜?
- [x] **T049** `[AC-21]` `[Phase 5]` `[Size: M]` 瀹炵幇鐧诲綍椤点€佸簲鐢ㄥ竷灞€涓庤矾鐢卞畧鍗紙鎸夎鑹查殣钘忓叆鍙ｏ紝瓒婃潈璺?403 椤碉級銆?  - **鏂囦欢**锛歚frontend/src/views/LoginView.vue`銆乣frontend/src/layouts/MainLayout.vue`銆乣frontend/src/router/guards.ts`銆乣frontend/src/views/ForbiddenView.vue`
  - **渚濊禆**锛歍042, T045
  - **楠岃瘉**锛氭暀甯堢櫥褰曞悗鐪嬩笉鍒般€屽鍏ョ‘璁ゃ€嶃€屽缓璁鎵广€嶅叆鍙ｏ紱鐩存帴杈撳叆 URL 琚嫤鎴苟鎻愮ず
  - **瀹屾垚鍒ゆ嵁**锛欰C-21 鍦?UI 灞傜殑涓ゆ潯璺緞锛堥殣钘?+ 鎷︽埅锛夊潎鍙
  - **鏉ユ簮**锛歚spec.md#AC-21`銆乣plan.md#3 鐘舵€佺瓥鐣

- [x] **T050** `[AC-01]` `[AC-02]` `[Phase 5]` `[Size: M]` 瀹炵幇鏉ユ簮鐧昏涓庡鍏ラ〉锛堜笂浼犮€佹牎楠岀粨鏋溿€侀敊璇槑缁嗐€佺‘璁ゅ叆搴擄級銆?  - **鏂囦欢**锛歚frontend/src/views/SourceListView.vue`銆乣frontend/src/views/ImportListView.vue`銆乣frontend/src/views/ImportDetailView.vue`銆乣frontend/src/components/ImportErrorTable.vue`
  - **渚濊禆**锛歍049, T047
  - **楠岃瘉**锛氫笂浼犳牱渚嬫枃浠跺悗灞曠ず閫愯閿欒锛涙湭鎺堟潈鏉ユ簮鎻愪氦灞曠ず 422 鏂囨
  - **瀹屾垚鍒ゆ嵁**锛氬洓鎬侊紙鍔犺浇/绌?閿欒/鏃犳潈闄愶級榻愬叏锛涚‘璁ゅ叆搴撴寜閽彈鐘舵€佹帶鍒?  - **鏉ユ簮**锛歚spec.md#AC-01/02`銆乣docs/api-contract.md#1`

- [x] **T051** `[AC-05]` `[AC-06]` `[Phase 5]` `[Size: M]` 瀹炵幇涓绘暟鎹〉闈紙浼佷笟/宀椾綅/鎷涜仒闇€姹傘€佺増鏈摼銆佹函婧愪俊鎭級銆?  - **鏂囦欢**锛歚frontend/src/views/MasterDataView.vue`銆乣frontend/src/views/JobDetailView.vue`銆乣frontend/src/components/VersionTimeline.vue`銆乣frontend/src/components/SourceBadge.vue`
  - **渚濊禆**锛歍049, T048
  - **楠岃瘉**锛氫换鎰忚褰曡鎯呮樉绀烘潵婧愩€佹壒娆°€佹椂闂淬€佹搷浣滀汉锛涚増鏈摼鍙睍寮€瀵规瘮
  - **瀹屾垚鍒ゆ嵁**锛欰C-05/06 鐨勫彲瑙佸瓧娈典笌鍚庣 DTO 涓€鑷?  - **鏉ユ簮**锛歚spec.md#AC-05/06`銆乣docs/api-contract.md#4`

- [x] **T052** `[AC-07]` `[AC-08]` `[AC-10]` `[AC-11]` `[Phase 5]` `[Size: M]` 瀹炵幇鎶€鑳藉鏍搁〉锛堝垎绾ф爣璁般€佸鏍稿喅瀹氥€佷慨姝ｃ€佸悓涔夊悎骞讹級銆?  - **鏂囦欢**锛歚frontend/src/views/SkillReviewView.vue`銆乣frontend/src/components/RiskBadge.vue`銆乣frontend/src/components/SkillMergeDialog.vue`
  - **渚濊禆**锛歍049, T048
  - **楠岃瘉**锛氬叧閿瓧娈垫樉绀恒€屽緟澶嶆牳銆嶄笖涓嶆樉绀虹敓鏁堟爣璁帮紱鍚堝苟鍚庡垪琛ㄥ嵆鏃舵洿鏂?  - **瀹屾垚鍒ゆ嵁**锛欰C-07/08/10/11 鐨勬搷浣滆矾寰勫潎鍙揪
  - **鏉ユ簮**锛歚spec.md#AC-07/08/10/11`

- [x] **T053** `[AC-12]` `[Phase 5]` `[Size: M]` 瀹炵幇鍒嗘瀽椤碉紙鐑害鐑姏鍥俱€佽秼鍔跨嚎銆佸叧鑱旂綉缁溿€佸彛寰勮鏄庯級銆?  - **鏂囦欢**锛歚frontend/src/views/AnalysisView.vue`銆乣frontend/src/components/HeatMap.vue`銆乣frontend/src/components/TrendChart.vue`銆乣frontend/src/components/AssociationGraph.vue`
  - **渚濊禆**锛歍049, T048
  - **楠岃瘉**锛氬垏鎹㈠尯鍩?绐楀彛鍚庡浘琛ㄥ埛鏂帮紱鍙ｅ緞璇存槑闅忓浘灞曠ず
  - **瀹屾垚鍒ゆ嵁**锛欰C-12 鐨勫彲鍥炴函鍏ュ彛锛堟煡鐪嬫壒娆★級瀛樺湪
  - **鏉ユ簮**锛歚spec.md#AC-12`

- [x] **T054** `[AC-13]` `[AC-15]` `[Phase 5]` `[Size: M]` 瀹炵幇棰勬祴椤碉紙鍙戣捣銆佸彂甯冦€佸绠椼€佹帓琛屻€侀璀︽竻鍗曚笌鍏抽棴锛夈€?  - **鏂囦欢**锛歚frontend/src/views/ForecastView.vue`銆乣frontend/src/views/AlertListView.vue`銆乣frontend/src/components/ForecastTable.vue`
  - **渚濊禆**锛歍049, T048
  - **楠岃瘉**锛氶娴嬭灞曠ず鏁板€?鍖洪棿+鏂规硶璇存槑锛涙牱鏈笉瓒虫椂灞曠ず銆屼粎渚涘弬鑰冦€嶆爣绛?  - **瀹屾垚鍒ゆ嵁**锛欰C-13/15 鐨勫睍绀鸿绱犻綈鍏紝鍙戝竷鍓嶉渶浜屾纭
  - **鏉ユ簮**锛歚spec.md#AC-13/15`

- [x] **T055** `[AC-17]` `[AC-19]` `[Phase 5]` `[Size: M]` 瀹炵幇璇剧▼瑕嗙洊涓庢渚嬭祫婧愰〉锛堣鐩?缂哄彛銆佹绱€佷笂浼犮€佺増鏈級銆?  - **鏂囦欢**锛歚frontend/src/views/CourseCoverageView.vue`銆乣frontend/src/views/CaseResourceView.vue`
  - **渚濊禆**锛歍049, T048
  - **楠岃瘉**锛氳绋嬭鎯呮樉绀鸿鐩栫煡璇嗙偣涓庣己鍙ｏ紱妗堜緥鎸夌煡璇嗙偣妫€绱㈠懡涓?  - **瀹屾垚鍒ゆ嵁**锛欰C-17/19 鐨勭己鍙ｆ爣娉ㄤ笌妫€绱㈢粨鏋滃彲鐐瑰嚮杩涘叆璇︽儏
  - **鏉ユ簮**锛歚spec.md#AC-17/19`
  - **瀹炵幇琛ヨ**锛氳绋嬪垪琛ㄤ笌瑕嗙洊鎺ュ彛鐢?curriculum-service 鐨?`CourseController`锛圙ET /api/v1/courses銆丟ET /api/v1/courses/{id}/coverage锛夊湪鑱旇皟鏃惰ˉ榻愶紱妗堜緥涓婁紶璧版棦鏈?`POST /api/v1/cases`銆?
- [x] **T056** `[AC-18]` `[Phase 5]` `[Size: M]` 瀹炵幇骞村害寤鸿涓庨厤濂楅」鐩竻鍗曢〉锛堜緷鎹摼銆佽瘎瀹°€佸綊妗ｏ級銆?  - **鏂囦欢**锛歚frontend/src/views/ProposalListView.vue`銆乣frontend/src/views/ProposalDetailView.vue`銆乣frontend/src/components/EvidencePanel.vue`
  - **渚濊禆**锛歍049, T047
  - **楠岃瘉**锛氬缓璁鎯呭彲閫愭潯灞曞紑渚濇嵁锛涜瘎瀹℃搷浣滃悗鐘舵€佸嵆鏃跺埛鏂?  - **瀹屾垚鍒ゆ嵁**锛欰C-18 鐨勩€屼緷鎹彲杩芥函銆嶅湪 UI 涓婂彲楠岃瘉
  - **鏉ユ簮**锛歚spec.md#AC-18`

- [x] **T057** `[AC-20]` `[AC-21]` `[AC-22]` `[Phase 5]` `[Size: M]` 瀹炵幇瀹¤涓庣郴缁熺鐞嗛〉锛堟棩蹇楃瓫閫夈€佸彧璇绘彁绀恒€佸鍑恒€佺敤鎴疯鑹诧級銆?  - **鏂囦欢**锛歚frontend/src/views/AuditView.vue`锛堝鐢ㄦ棦鏈夎矾鐢遍〉锛屾湭鍙﹀缓 AuditLogView锛夈€乣frontend/src/views/UserRoleView.vue`銆乣frontend/src/components/AuditExportDialog.vue`銆乣frontend/src/stores/audit.ts`銆乣frontend/src/stores/userAdmin.ts`锛涘悗绔?`system-service/.../interfaces/web/UserController.java`銆乣application/user/UserAdminService.java`
  - **渚濊禆**锛歍049, T047
  - **楠岃瘉**锛氬璁″憳鐣岄潰鏃犵紪杈?鍒犻櫎鍏ュ彛锛涘鍑哄悗鎻愮ず鐢熸垚鏃堕棿涓庢搷浣滀汉
  - **瀹屾垚鍒ゆ嵁**锛欰C-20/22 鐨?UI 绾︽潫鍙锛孉C-21 鐨勮鑹茬鐞嗗彲鎿嶄綔
  - **鏉ユ簮**锛歚spec.md#AC-20/21/22`

## 7. Phase 6 鈥?鑱旇皟銆侀壌鏉冧笌濂戠害琛ュ己

- [x] **T058** `[AC-02]` `[AC-14]` `[Phase 6]` `[Size: S]` 瀹屾垚 4xx/5xx 閿欒鏂囨鏄犲皠涓?422 涓氬姟鐮佹彁绀猴紙鍚€屼负浠€涔?+ 鎬庝箞鍔炪€嶏級銆?  - **鏂囦欢**锛歚frontend/src/api/errorMap.ts`銆乣frontend/src/components/ErrorState.vue`
  - **渚濊禆**锛歍057
  - **楠岃瘉**锛氶€愮爜瑙﹀彂锛?22 鍥涚被銆?03銆?03锛夊苟妫€鏌ユ枃妗堜笌澶勭悊鍏ュ彛
  - **瀹屾垚鍒ゆ嵁**锛氭棤瑁歌嫳鏂囬敊璇爜鐩存帴鏆撮湶缁欑敤鎴?  - **鏉ユ簮**锛歚docs/api-contract.md#3`銆乣plan.md#3 鑱斿姩绾︽潫`

- [x] **T059** `[ARCH-D2]` `[Phase 6]` `[Size: S]` 寤虹珛濂戠害鍚屾妫€鏌ワ細鍚庣瀵煎嚭 `contract.json`锛屽墠绔剼鏈瘮瀵瑰瓧娈典笌鍙┖鎬э紝CI 闃绘柇宸紓銆?  - **鏂囦欢**锛歚docs/api/contract.json`銆乣frontend/scripts/check-contract.mjs`銆乣.github/workflows/contract.yml`
  - **渚濊禆**锛歍045, T044
  - **楠岃瘉**锛氭晠鎰忓垹闄や竴涓瓧娈靛悗鑴氭湰閫€鍑虹爜闈?0
  - **瀹屾垚鍒ゆ嵁**锛氬绾﹀樊寮傚湪 CI 鍙锛岄樆鏂悎骞?  - **鏉ユ簮**锛歚plan.md#3 鑱斿姩绾︽潫`

- [x] **T060** `[AC-20]` `[Phase 6]` `[Size: S]` 鑱旇皟瀹¤澶辫触闃绘柇锛氭ā鎷熷璁″簱涓嶅彲鍐欙紝涓绘搷浣滆繑鍥?503 涓斾笉钀戒笟鍔℃暟鎹€?  - **鏂囦欢**锛歚backend/system-service/src/test/java/cn/njuit/system/audit/AuditFailClosedTest.java`銆乣docs/ops/audit-fail-closed.md`
  - **渚濊禆**锛歍044, T057
  - **楠岃瘉**锛氭晠闅滄敞鍏ヤ笅涓氬姟琛?0 鏂板銆佸搷搴?503銆佸憡璀︽棩蹇楀惈 traceId
  - **瀹屾垚鍒ゆ嵁**锛欰C-20 鐨勫け璐ヨ矾寰勪笌姝ｅ父璺緞鍧囬獙璇?  - **鏉ユ簮**锛歚plan.md#4 浜嬪姟琛╜銆乣spec.md#AC-20`

- [x] **T061** `[AC-21]` `[Phase 6]` `[Size: S]` 瀹屾垚浜旂被瑙掕壊 脳 鍏抽敭鍔ㄤ綔鐨勬潈闄愯仈璋冪煩闃碉紙鍚墠绔嫤鎴笌鍚庣鎷掔粷鍙岄獙璇侊級銆?  - **鏂囦欢**锛歚docs/ops/permission-matrix.md`銆乣frontend/src/router/guards.test.ts`
  - **渚濊禆**锛歍042, T049
  - **楠岃瘉**锛氱煩闃甸€愭牸鎵ц锛屽墠绔嫤鎴垨鍚庣 403 鑷冲皯鍛戒腑涓€绉?  - **瀹屾垚鍒ゆ嵁**锛?5 鏍肩煩闃垫棤绌洪」
  - **鏉ユ簮**锛歚spec.md#REQ-14, AC-21`

- [ ] **T062** `[ARCH-D3]` `[Phase 6]` `[Size: S]` 璐€?TraceId 涓庣粨鏋勫寲鏃ュ織锛堣姹傚ご閫忎紶銆丮DC銆佸璁?request_id锛夈€?  - **鏂囦欢**锛歚backend/common/src/main/java/cn/njuit/common/web/TraceIdFilter.java`銆乣backend/gateway/src/main/resources/logback-spring.xml`
  - **渚濊禆**锛歍044
  - **楠岃瘉**锛氫竴娆″鍏ヨ姹傜殑鍝嶅簲澶淬€佸簲鐢ㄦ棩蹇椼€乣audit_log.request_id` 涓夊 traceId 鐩稿悓
  - **瀹屾垚鍒ゆ嵁**锛氫笁澶勫彲鍏宠仈妫€绱?  - **鏉ユ簮**锛歚plan.md#4 鍙娴嬫€

## 8. Phase 7 鈥?E2E銆佸彲瑙傛祴鎬т笌鏀跺熬

- [ ] **T063** `[AC-01]` `[AC-04]` `[AC-06]` `[AC-12]` `[AC-16]` `[Phase 7]` `[Size: M]` 缂栧啓涓婚摼璺?E2E锛氬鍏モ啋纭鈫掑鏍糕啋缁熻鈫掗娴嬧啋澶嶇畻銆?  - **鏂囦欢**锛歚frontend/e2e/main-flow.spec.ts`銆乣frontend/e2e/fixtures/sample-import.csv`
  - **渚濊禆**锛歍054, T053, T052
  - **楠岃瘉**锛歚pnpm e2e` 鍏ㄧ豢锛涘浐瀹氭牱渚嬫暟鎹彲閲嶅鎵ц
  - **瀹屾垚鍒ゆ嵁**锛氶摼璺腑姣忎竴姝ョ殑杩芥函涓庣姸鎬佸湪 UI 鍙
  - **鏉ユ簮**锛歚plan.md#5 娴嬭瘯鍒嗗眰`銆乣spec.md#AC-01/04/06/12/16`

- [ ] **T064** `[AC-18]` `[AC-20]` `[AC-22]` `[Phase 7]` `[Size: S]` 缂栧啓寤鸿涓庡璁?E2E锛氬勾搴﹀缓璁墺4 椤光啋璇勫鈫掑璁″鍑衡啋鏃ュ織涓嶅彲鏀广€?  - **鏂囦欢**锛歚frontend/e2e/proposal-audit.spec.ts`
  - **渚濊禆**锛歍056, T057
  - **楠岃瘉**锛欵2E 鏂█寤鸿鏁伴噺銆佷緷鎹摼鍙睍寮€銆佸鍑烘枃浠跺惈鐢熸垚鏃堕棿涓庢搷浣滀汉
  - **瀹屾垚鍒ゆ嵁**锛欰C-18/20/22 鐨勭鍒扮鏂█榻愬叏
  - **鏉ユ簮**锛歚spec.md#AC-18/20/22`

- [ ] **T065** `[ARCH-D4]` `[Phase 7]` `[Size: S]` 瀹炵幇鍋ュ悍妫€鏌ヤ笌姣忔棩宸℃锛堢増鏈鍎裤€佹壒娆″崱涓棿鎬併€侀娴嬮暱鏈熸瀯寤轰腑锛夈€?  - **鏂囦欢**锛歚backend/system-service/src/main/java/cn/njuit/system/application/system/InspectionJob.java`銆乣backend/common/src/main/java/cn/njuit/common/web/HealthController.java`
  - **渚濊禆**锛歍044
  - **楠岃瘉**锛氫汉涓哄埗閫犲鍎跨増鏈笌鍗′綇鎵规锛屽贰妫€鏃ュ織鍚勫懡涓竴鏉?  - **瀹屾垚鍒ゆ嵁**锛氬贰妫€缁撴灉鍙煡涓旀湁鍛婅绾у埆鍖哄垎
  - **鏉ユ簮**锛歚plan.md#4 鍙娴嬫€

- [ ] **T066** `[Phase 7]` `[Size: S]` 鍙戝竷鍓嶆鏌ワ細26 鏉?AC 娴嬭瘯璁板綍銆佸绾﹀悓姝ャ€佽縼绉诲彲閲嶆斁銆佹枃妗ｄ笌鐘舵€佸洖濉€?  - **鏂囦欢**锛歚docs/release-checklist.md`銆乣AGENTS.md`
  - **渚濊禆**锛歍058鈥揟065
  - **楠岃瘉**锛氶€愰」鍕鹃€夊苟闄勫懡浠よ緭鍑猴紱`mvn verify` 涓?`pnpm build && pnpm test` 鍏ㄧ豢
  - **瀹屾垚鍒ゆ嵁**锛歝hecklist 鏃犳湭鍕鹃€夐」锛汚GENTS 搂8 鐘舵€佹洿鏂颁负銆屼唬鐮佸凡鍒濆鍖栥€?  - **鏉ユ簮**锛歚plan.md#6 瀹炴柦璺緞`銆乣AGENTS.md#6 宸ョ▼绾﹀畾`

## 8.5 Phase 2鈥? 琛ュ己浠诲姟锛圓C-23..26锛屾寜鏍囩鍦ㄥ搴?Phase 鎵ц锛?
- [x] **T067** `[AC-23]` `[Phase 2]` `[Size: S]` 缂栧啓瀵煎叆骞傜瓑绛栫暐娴嬭瘯锛氬悓婧愬悓鏂囦欢浜屾鎻愪氦杩斿洖鏃㈡湁鎵规銆佹寚绾逛笉鍚屽垯鏂板缓銆佽法婧愬悓鏂囦欢涓嶄簰鏂ャ€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicyTest.java`
  - **渚濊禆**锛歍005
  - **楠岃瘉**锛? 鏉＄敤渚嬫柇瑷€杩斿洖鏃㈡湁 `batch_id` / 鏂板缓 / 涓嶅啿绐?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?INV-08 涓?AC-23 鐨勬鍙嶄緥
  - **鏉ユ簮**锛歚spec.md#INV-08, AC-23`銆乣db-design.md#CONSTRAINT-30`

- [x] **T068** `[AC-23]` `[Phase 2]` `[Size: S]` 瀹炵幇 `ImportIdempotencyPolicy`锛坰ha256 鎸囩汗 + 鏉ユ簮缁村害鍞竴閿級骞堕€氳繃 T067銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicy.java`銆乣backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`
  - **渚濊禆**锛歍067
  - **楠岃瘉**锛歍067 鍏ㄧ豢锛涢噸澶嶆彁浜ゆ帴鍙ｈ繑鍥?200 鏃㈡湁鎵规鑰岄潪 409
  - **瀹屾垚鍒ゆ嵁**锛氬敮涓€閿啿绐佽杞崲涓哄箓绛夎繑鍥烇紝涓嶄骇鐢熺浜屾壒娆?  - **鏉ユ簮**锛歚spec.md#AC-23`銆乣plan.md#4 浜嬪姟琛╜

- [x] **T069** `[AC-24]` `[Phase 3]` `[Size: S]` 缂栧啓闅旂鏁版嵁涓嶅弬涓庣粺璁?棰勬祴鐨勬祴璇曪紙闅旂銆佸緟琛ュ叏銆佹甯镐笁鎬佸姣旓級銆?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/analysis/QuarantineExclusionTest.java`
  - **渚濊禆**锛歍005, T030
  - **楠岃瘉**锛氬悓涓€鎶€鑳藉湪鍚殧绂绘暟鎹笌鎺掗櫎鍚庤鏁颁笉鍚岋紱棰勬祴杈撳叆蹇収涓嶅惈闅旂琛?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-24 涓?INV-09锛屽彛寰勮鏄庡惈闅旂鏁伴噺
  - **鏉ユ簮**锛歚spec.md#INV-09, AC-24`

- [x] **T070** `[AC-24]` `[Phase 3]` `[Size: S]` 瀹炵幇缁熻涓庨娴嬭緭鍏ョ殑闅旂杩囨护骞堕€氳繃 T069銆?  - **鏂囦欢**锛歚backend/data-service/src/main/resources/db/migration/V6__eligible_job_skill_view.sql`銆乣backend/data-service/src/main/java/cn/njuit/data/application/analysis/StatService.java`銆乣StatMapper.xml`
  - **渚濊禆**锛歍069
  - **楠岃瘉**锛歍069 鍏ㄧ豢锛沗stat_result` 涓?`forecast_input_series` 钀藉簱鍓嶇粺涓€璧板悓涓€杩囨护鍣?  - **瀹屾垚鍒ゆ嵁**锛氳繃婊ら€昏緫鍗曠偣瀹炵幇锛屼袱涓皟鐢ㄦ柟澶嶇敤
  - **鏉ユ簮**锛歚spec.md#AC-24`銆乣plan.md#4 浜嬪姟琛╜

- [x] **T071** `[AC-25]` `[Phase 3]` `[Size: S]` 缂栧啓瑕嗙洊瀵煎叆澶嶆牳娴嬭瘯锛歅ENDING 涓嶅彲鐢熸晥銆丄PPROVED 鐢熸晥銆丷EJECTED 缁堟銆佸彂璧蜂汉鑷琚嫆銆?  - **鏂囦欢**锛歚backend/system-service/src/test/java/cn/njuit/system/domain/review/ReviewRequestPolicyTest.java`
  - **渚濊禆**锛歍008
  - **楠岃瘉**锛? 鏉＄敤渚嬶紱鑷杩斿洖 403锛涙湭澶嶆牳鎵规 `status` 淇濇寔鍘熷€?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?INV-10 涓?AC-25 鐨勫洓绉嶇姸鎬佽矾寰?  - **鏉ユ簮**锛歚spec.md#INV-10, AC-25`銆乣db-design.md#CONSTRAINT-33`

- [x] **T072** `[AC-25]` `[Phase 3]` `[Size: M]` 瀹炵幇澶嶆牳鍗曟湇鍔′笌瑕嗙洊瀵煎叆缁戝畾锛氬彂璧枫€佸鎵广€佺敓鏁堛€佹嫆缁濓紝骞舵帴鍏?`data-service` 瑕嗙洊娴佺▼銆?  - **鏂囦欢**锛歚backend/system-service/src/main/java/cn/njuit/system/application/review/ReviewService.java`銆乣ReviewRequestPolicy.java`銆乣HttpReviewApplier.java`銆乣backend/data-service/src/main/java/cn/njuit/data/application/ingest/OverwriteReviewService.java`銆乣backend/data-service/src/main/resources/db/migration/V5__overwrite_staging.sql`
  - **渚濊禆**锛歍071
  - **楠岃瘉**锛歍071 鍏ㄧ豢锛涜鐩栨壒娆?`APPLIED` 鍓嶅繀椤诲瓨鍦?`APPROVED` 澶嶆牳鍗?  - **瀹屾垚鍒ゆ嵁**锛氬鏍稿崟鐘舵€佹満涓?`plan.md` 涓€鑷达紝鎺ュ彛鍦?`docs/api-contract.md` 鐨?`/reviews` 涓嬪彲瑙?  - **鏉ユ簮**锛歚spec.md#AC-25`銆乣plan.md#4`

- [x] **T073** `[AC-26]` `[Phase 3]` `[Size: S]` 缂栧啓鎻愮ず璇嶇増鏈笌閲嶆斁娴嬭瘯锛氬悓 `prompt_version + model_version + input_hash` 杩斿洖鍚岀粨鏋滐紝鐗堟湰鍙樻洿鍚庢棫缁撴灉浠嶅彲閲嶆斁銆?  - **鏂囦欢**锛歚backend/ai-service/src/test/java/cn/njuit/ai/application/extract/PromptReplayTest.java`
  - **渚濊禆**锛歍006
  - **楠岃瘉**锛氬浐瀹氳緭鍏ラ噸鏀句袱娆＄粨鏋滀竴鑷达紱`prompt_version` 缂哄け鏃舵嫆缁濊皟鐢?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-26 涓?INV-04 鐨勬ā鍨?鐗堟湰璁板綍瑕佹眰
  - **鏉ユ簮**锛歚spec.md#AC-26`銆乣docs/prompts/ai-business-prompts.md#鐗堟湰璁板綍`

- [x] **T074** `[AC-26]` `[Phase 3]` `[Size: S]` 瀹炵幇 `PromptRegistry` 涓庤皟鐢ㄨ褰曪紙鐗堟湰銆佹ā鍨嬨€佽緭鍏ユ寚绾广€佽€楁椂銆佺粨鏋滄憳瑕侊級骞堕€氳繃 T073銆?  - **鏂囦欢**锛歚backend/ai-service/src/main/java/cn/njuit/ai/infrastructure/prompt/PromptRegistry.java`銆乣backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractTaskService.java`
  - **渚濊禆**锛歍073
  - **楠岃瘉**锛歍073 鍏ㄧ豢锛沗extract_result` 淇濆瓨 `prompt_version`銆乣model_version`銆乣input_hash`
  - **瀹屾垚鍒ゆ嵁**锛氭彁绀鸿瘝姝ｆ枃涓嶈繘鍏ヤ唬鐮侊紝鍙瓨鐗堟湰寮曠敤
  - **鏉ユ簮**锛歚spec.md#AC-26`銆乣docs/prompts/ai-business-prompts.md`

- [x] **T075** `[AC-27]` `[Phase 3]` `[Size: S]` `[闈濼DD]` 寤虹珛 `region_dict` 鍖哄煙瀛楀吀锛氳鐩栨暟鎹泦涓?270 涓煄甯傚埌鐪?鐩磋緰甯傜殑鏄犲皠锛屾湭鍛戒腑鍩庡競杩涢殧绂诲苟鐧昏璐ㄩ噺鍙拌处銆?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/dataset/DatasetImportService.java`锛坄ensureRegions()`锛夈€乣backend/data-service/src/main/resources/dataset/city-province.json`
  - **渚濊禆**锛歍005
  - **楠岃瘉**锛歚SELECT COUNT(*) FROM region_dict` = 270锛涘鍏?13,464 琛屽悗 `region_province` 涓虹┖/鏈煡鐨勮鏁颁负 0锛沗uk_region_city` 鐢?`INSERT IGNORE` 淇濊瘉骞傜瓑
  - **瀹屾垚鍒ゆ嵁**锛氬煄甯傗啋鐪佹槧灏勬棤姝т箟锛涘瓧鍏稿彧澧炰笉鏀癸紙INV-06锛?  - **璇存槑**锛氬崱鐗囧師鍐?`V2_1__region_dict.sql` + `seed/region_dict.csv`锛屽疄闄呭煄甯傛槧灏勬潵鑷敤鎴锋暟鎹泦锛堝煄甯傚悕鍞竴锛屼笉閲嶅锛夛紝浠?JSON 璧勬簮闅忎唬鐮佸彂甯冿紝杩佺Щ宸插湪 V2 寤鸿〃銆?  - **鏉ユ簮**锛歚db-design.md#TABLE-38`銆乣spec.md#AC-27`

- [x] **T076** `[AC-01]` `[Phase 3]` `[Size: M]` `[闈濼DD]` 灏嗘櫤鑱旀嫑鑱?2024 鏁版嵁闆嗭紙13,464 琛?脳 19 鍒楋級鐧昏鏉ユ簮銆佸缓绔嬪鍏ユ壒娆″苟鍏ㄩ噺鍏ュ簱锛屽舰鎴愰鏈熸暟鎹熀绾裤€?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/dataset/{DatasetImportService,ZhilianWorkbookReader,DatasetTaxonomy}.java`銆乣interfaces/web/DatasetController.java`銆乣scripts/sample-import` 鍚岄摼璺?  - **渚濊禆**锛歍005銆乀075
  - **楠岃瘉**锛堝疄璺?batch 12锛?026-12-03锛夛細`import_batch` total_rows=13,464銆乻tatus=IMPORTED銆佹潵婧?ZL2024锛沗job_posting`=13,380锛?4 涓噸澶嶉敭鎸夎鐩栧鐞嗭紝`record_version`=84锛夛紱`enterprise`=1,931锛沗job`=11,855锛沗region_province` 鏈煡=0锛涙弿杩?HTML 鏍囩娈嬬暀=0锛?07 鏉℃棤钖祫锛堟暟鎹泦鍘熺┖锛夈€?  - **瀹屾垚鍒ゆ嵁**锛氭函婧愬彲鏌ワ紙INV-01锛夛紱閲嶅瀵煎叆鍛戒腑 AC-23 骞傜瓑锛涙寜鐪?甯備笌鍙戝竷骞翠唤鍙嚭鏁?  - **璇存槑**锛氬崱鐗囧師鍐欍€?3,464 琛屽叏閮ㄨ惤 job_posting銆佸矖浣?8,769 绉嶃€嶁€斺€旀寜 INV-08 鍚岄敭瑕嗙洊鍚庢槸 13,380 鏉℃嫑鑱橀渶姹傦紱8,769 鏄暟鎹泦閲屽叏灞€涓嶅悓鐨勫矖浣嶅悕绉版暟锛宍job` 琛ㄦ寜浼佷笟鑱氬悎鍚庝负 11,855 琛屻€?  - **鏉ユ簮**锛歚spec.md#REQ-01, AC-01, AC-27`銆佹櫤鑱旀嫑鑱?2024 鏁版嵁闆嗐€佺敤鎴?2026-11-30 鎸囦护

- [x] **T077** `[AC-27]` `[Phase 3]` `[Size: M]` 缂栧啓鏁版嵁闆嗗鍏ラ獙鏀舵祴璇曪細鍏ㄩ噺钀藉簱銆乣dedupe_key` 鍞竴銆丠TML 鏍囩娈嬬暀 0銆佸煄甯傛槧灏?100%銆侀噸澶嶅鍏ユ柊澧?0 琛屻€?  - **鏂囦欢**锛歚backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`锛? 渚嬶細3 琛?mini xlsx 娓呮礂/瑕嗙洊/鏋氫妇鏂█ + 閲嶅涓婁紶杩斿洖鏃㈡湁鎵规锛夈€乣DatasetTaxonomyTest.java`锛? 渚嬶級
  - **渚濊禆**锛歍075銆乀076
  - **楠岃瘉**锛歚mvn -q -pl data-service -am test -Dtest=DatasetImportTest` 閫氳繃锛?/2锛?9.8s锛夛紱鍏ㄩ噺楠屾敹璁板綍瑙?`logs/verify3.sql` 杈撳嚭锛?3,380 / 1,931 / 11,855 / HTML 0 / 270 鍩庡競锛?  - **瀹屾垚鍒ゆ嵁**锛氳鐩?AC-27 鍏ㄩ儴 Then 鏉′欢锛涘叏閲忚窇鎵逛笌鑷姩鍖栫敤渚嬩簰琛?  - **璇存槑**锛氬崱鐗囧師鍐?`DatasetLoadTest` 鏂█ COUNT=13,464锛涙敼涓恒€屽鍣ㄥ唴 mini xlsx 鑷姩鍖?+ 鍏ㄩ噺瀹炶窇璁板綍銆嶏紝閬垮厤 CI 姣忔瀵煎叆 13k 琛屻€?  - **鏉ユ簮**锛歚spec.md#AC-27`

- [x] **T078** `[AC-27]` `[Phase 3]` `[Size: M]` 瀹炵幇瀵煎叆娓呮礂绠￠亾骞堕€氳繃 T077锛欻TML 鍘绘爣绛俱€佸鍘?缁忛獙/钖祫褰掍竴銆乣dedupe_key` 鐢熸垚銆佽绾ч敊璇殧绂汇€?  - **鏂囦欢**锛歚backend/data-service/src/main/java/cn/njuit/data/application/dataset/DatasetTaxonomy.java`銆乣ZhilianWorkbookReader.java`銆乣DatasetImportService.java`銆乣application/ingest/ImportRow.java`銆乣application/ingest/IngestApplicationService.java`
  - **渚濊禆**锛歍077
  - **楠岃瘉**锛歚mvn -q -pl data-service -am test` 鍏ㄧ豢锛涘箓绛夐噸璺戞柊澧?0 琛岋紱`&lt;div&gt;` 鍙岄噸缂栫爜涓庢湯灏炬湭闂悎 `<div` 鍧囪娓呮帀锛坄DatasetTaxonomyTest` 绗?3 渚嬶級
  - **瀹屾垚鍒ゆ嵁**锛氭竻娲楄鍒欏啓鍏?`docs/samples/zhilian-mapping.md`锛屼笌 AC-27 涓€鑷?  - **璇存槑**锛氬崱鐗囧師鍐?`DatasetImporter`/`FieldNormalizer`锛屽疄闄呮寜鑱岃矗鎷嗕负 Taxonomy锛堢函鍑芥暟锛? Reader锛圥OI锛? Service锛堢紪鎺掞級锛屽鐢ㄦ棦鏈?ingest 鍑嗗叆涓庤拷婧摼璺€?  - **鏉ユ簮**锛歚spec.md#AC-27`銆乣db-design.md#6.1-B`

## 9. 杩芥函鐭╅樀

### AC 鈫?浠诲姟

| AC | 娴嬭瘯浠诲姟 | 瀹炵幇浠诲姟 |
|---|---|---|
| AC-01 | T022, T046, T063 | T023, T047, T050 |
| AC-02 | T010, T022, T046, T058 | T011, T023, T047 |
| AC-03 | T012 | T013 |
| AC-04 | T012, T063 | T013 |
| AC-05 | T024, T051 | T025, T051 |
| AC-06 | T024, T051, T063 | T025, T051 |
| AC-07 | T014, T052 | T015, T052 |
| AC-08 | T028, T048, T052 | T029, T048, T052 |
| AC-09 | T014 | T015 |
| AC-10 | T026, T052 | T027, T052 |
| AC-11 | T026, T052 | T027, T052 |
| AC-12 | T020, T031, T063 | T021, T032, T053 |
| AC-13 | T016, T033, T048 | T017, T034, T054 |
| AC-14 | T016, T058 | T017 |
| AC-15 | T018, T033 | T019, T034, T054 |
| AC-16 | T033, T063 | T034 |
| AC-17 | T035, T055 | T036, T055 |
| AC-18 | T018, T039, T064 | T040, T056 |
| AC-19 | T037, T055 | T038, T055 |
| AC-20 | T043, T060, T064 | T044, T057 |
| AC-21 | T041, T061 | T042, T049 |
| AC-22 | T043, T064 | T044, T057 |
| AC-23 | T067 | T068 |
| AC-24 | T069 | T070 |
| AC-25 | T071 | T072 |
| AC-26 | T073 | T074 |
| AC-27 | T077 | T075, T078 |

### 琛?鈫?杩佺Щ浠诲姟

| schema / 琛?| 杩佺Щ浠诲姟 | 鏈嶅姟 |
|---|---|---|
| data_db锛歍ABLE-01..05锛圴1锛?| T004 | data-service |
| data_db锛歍ABLE-06..10銆?3..14銆?7..30銆?8锛圴2锛?| T005 | data-service |
| ai_db锛歍ABLE-11..12銆?5..20锛圴3锛?| T006 | ai-service |
| curriculum_db锛歍ABLE-21..26锛圴4锛?| T007 | curriculum-service |
| system_db锛歍ABLE-31..36锛圴5锛夈€乀ABLE-37锛圴6锛?| T008 | system-service |
| 鍏ㄥ簱 38 琛ㄦ牎楠?| T008锛圡igrationConstraintTest锛?| common锛堟祴璇曪級 |

## 10. 鍚庣画 / 寰呯‘璁や换鍔★紙涓嶈繘鍏ュ綋鍓嶆墽琛岋級

| 椤?| 鍘熷洜 | 瑙﹀彂鏉′欢 |
|---|---|---|
| 鍚堣閲囬泦鍣ㄦ帴鍏ワ紙TBD-01锛?| 鏁版嵁婧愭湭瀹?| 鏉ユ簮娓呭崟涓庢巿鏉冩柟寮忕‘璁ゅ悗鎷嗗垎 |
| 鍏ㄦ枃妫€绱笌鍚戦噺妫€绱紙TBD-04銆両NDEX-38锛?| 鎶€鏈€夊瀷鏈喅 | 鏄庣‘妫€绱㈤渶姹傚悗璇勪及 |
| 缁嗙矑搴︽潈闄愮煩闃点€佸畨鍏ㄧ鐞嗗憳浜洪€夛紙TBD-02/04锛?| 涓氬姟鏂规湭纭 | 纭鍚庢浛鎹㈣鑹茬骇鍏滃簳骞舵寚瀹氬鏍镐汉 |
| 瑙掕壊/鏉冮檺鍒濆绉嶅瓙鏁版嵁 | db-design 鏈鐩?| 纭鍒濆璐﹀彿娓呭崟鍚庤ˉ V7 杩佺Щ锛坰ystem-service锛?|
| Word/PDF 鎶ュ憡瀵煎嚭 | 渚濊禆搴撳吋瀹规€ф湭楠岃瘉 | M5 楠岃瘉 Excel 瀵煎嚭鍚庤瘎浼?|
| 绉诲姩绔笌澶氳瑷€ | 鏄庣‘涓嶅湪棣栫増 | 浜屾湡 |
| 瀹瑰櫒鍖栭儴缃蹭笌澶囦唤婕旂粌锛圖9锛?| 棣栫増鍗曟満 Compose 瓒冲 | M6 鑱旇皟鍚庢寜闇€鎵ц |

## 11. 鏀跺熬鑷

- [x] 姣忔潯娴嬭瘯浠诲姟鍧囧甫 `[AC-*]`锛圱008/T059/T062 涓烘灦鏋勬牎楠岋紝闈?AC 娴嬭瘯锛屽凡鏍?`[ARCH-*]`锛?- [x] 鏃?`[Size: L]`锛涙渶澶т负 M
- [x] 渚濊禆鏃犵幆锛歅hase N 鍙緷璧栧悓 Phase 鍓嶅簭鎴栨洿鏃?Phase
- [x] 鏂囦欢璺緞鍧囦负鐩稿椤圭洰鏍圭洰褰曠殑瀹屾暣璺緞
- [x] 27 鏉?AC 鍏ㄩ儴鏈夋祴璇曚换鍔¤鐩栵紙瑙?搂9锛?- [x] 7 涓?Phase 涓?M1鈥揗6 鏈夋槑纭槧灏勶紙瑙?搂1锛?- [x] 38 寮犺〃鍏ㄩ儴鏈夎縼绉讳换鍔★紙瑙?搂9锛?- [x] 鍚庣画椤规湭娣峰叆褰撳墠浠诲姟锛堣 搂10锛?- [x] 鍏?78 鏉′换鍔★紙T001鈥揟078锛夛紝T075鈥揟078 涓烘櫤鑱旀暟鎹泦瀛楀吀銆佸叆搴撲笌楠屾敹
