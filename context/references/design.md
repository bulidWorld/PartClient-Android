# 小区主题功能说明书

居民注册时选择实际居住的小区，登录后在所在小区发布有截止时间的主题。其他居民浏览主题，在截止前接受邀请并加入主题聊天室。按目标流程，主题到期后，共同参与的居民可以评价主题，也可以逐一评价同场的其他参与人。当前接口已经支持受邀参与和参与人互评，主题评价及评价开放时间见第 6 节。

本文中的“小区”对应 REST 接口中的 `community`。主题列表中的“所有”按当前接口理解为当前小区内符合列表筛选条件的全部主题。

## 1. 注册与小区归属

1. 用户打开注册页，从可加入的小区列表中选择实际居住的小区。列表公开查询，仅返回启用的小区。现有注册接口要求填写 `communityId`，小区 ID 由数据库外键约束。实际居住情况由用户自行确认，现有接口没有住址核验流程。
2. 用户填写昵称和邮箱或手机号，使用注册验证码提交，可同时设置密码。注册成功即返回访问令牌、刷新令牌及用户资料。之后可以使用登录验证码或已设置的密码登录，每次登录只使用一种方式。
3. 登录后可查看个人资料，补充出生日期和性别，以便匹配有年龄或性别限制的主题。搬家后可切换小区。注册或上次成功切换起满 7 天才可切换到另一小区，重复提交当前小区不重置计时。已发布主题继续归属于发布时的小区。

| REST 接口 | 用途 |
| --- | --- |
| `GET /communities` | 获取可选小区，每项包含 `id`、`name`、`status`。 |
| `POST /auth/send-code` | 提交 `identityType`、`identityValue` 和 `purpose`，用途为 `register` 或 `login`。 |
| `POST /auth/register` | 提交身份信息、`code`、`nickname`、`communityId`，可选填 `password`。 |
| `POST /auth/login` | 提交身份信息，以及 `code` 或 `password`。 |
| `GET /me`、`PATCH /me` | 查看和更新当前用户资料。 |
| `PATCH /me/community` | 提交目标 `communityId`，切换当前小区。 |

[认证接口](../src/main/resources/rest-api/auth.yaml) · [用户与小区接口](../src/main/resources/rest-api/users.yaml)

## 2. 发布与管理主题

- 用户填写标题、详情和邀请截止时间，可按需指定年龄范围及允许的性别。系统根据登录用户确定发布者和小区，新主题状态为 `open`。按目标流程，截止时间是发布时的必填项。当前接口允许省略 `expiresAt`，也未强制要求提交将来的时间。省略截止时间的主题没有自动到期时间，可由发布者主动关闭。
- 发布时，系统为当时同小区、账号可用且符合年龄和性别条件的其他用户生成邀请收件记录。年龄按出生日期计算，有年龄条件时，缺少出生日期的用户无法匹配。发布本身不创建聊天室。
- 发布者可以修改标题、详情、参与条件和截止时间，也可以提前关闭主题。修改参与条件不会重新分发邀请。重复关闭返回当前主题，状态保持为 `closed`。

| REST 接口 | 用途 |
| --- | --- |
| `POST /topics` | 发布主题，必填 `title`（最多 80 个字符）和 `detail`。`expiresAt` 使用带时区的 ISO 8601 时间，可选条件为 `minAge`、`maxAge`、`genders`。 |
| `PATCH /topics/{topicId}` | 发布者编辑主题。请求体沿用发布接口，包含 `title` 和 `detail`。 |
| `POST /topics/{topicId}/close` | 发布者提前关闭主题，停止接受新参与人。 |

[主题接口](../src/main/resources/rest-api/topics.yaml)

## 3. 浏览主题与接受邀请

1. 用户可从主题列表或邀请收件箱打开详情。主题列表按当前小区、用户的年龄和性别条件筛选，按发布时间倒序返回。已知主题 ID 时，同小区用户可以查看详情。跨小区的主题不会出现在列表中，直接查询详情返回 `404`。
2. 打开详情与接受邀请是两个操作。用户可以把自己的邀请标为已读，再点击“接受邀请”。首次接受要求用户已有收件记录、主题仍开放且未到期、发布者账号可用。系统会重新检查接受人的当前小区和参与条件。发布者无法接受自己的邀请。
3. 第一位受邀者接受后，系统创建该主题唯一的聊天室，并把发布者和接受人加入房间。后续接受人加入同一个房间。接受成功返回 `accepted` 和 `roomId`，已经接受的用户重复提交仍返回原参与结果。

| REST 接口 | 用途 |
| --- | --- |
| `GET /topics` | 分页查看可见主题，可传 `status`。省略 `status` 时不按状态筛选。 |
| `GET /topics/{topicId}` | 查看标题、详情、发布者、参与条件、主题状态和截止时间。 |
| `GET /topics/receipts` | 查看当前用户在所在小区的邀请，支持按 `pending`、`accepted`、`expired` 筛选。 |
| `POST /topics/{topicId}/read` | 将自己的邀请标为已读，返回收件记录及 `readAt`。 |
| `POST /topics/{topicId}/accept` | 接受邀请。没有收件记录返回 `404`，参与条件已不满足返回 `403`，有待接受记录但主题已关闭或过期时返回 `409`。 |

`topic.status` 与收件记录的 `status` 来自不同对象。自然到期时，未接受的收件记录显示 `expired`，已接受记录仍为 `accepted`。主题详情中的 `topic.status` 可能仍是 `open`，因此 `GET /topics?status=open` 可能包含自然到期的主题。是否可以首次接受以服务端校验结果为准。

[主题接口](../src/main/resources/rest-api/topics.yaml) · [邀请处理实现](../src/main/java/com/partapp/partservice/persistence/repository/TopicParticipationService.java)

## 4. 聊天与参与人名单

发布者和已接受邀请的用户可进入聊天室，查看成员和消息、发送消息，并撤回自己发送的消息。主题到期或提前关闭后，已有成员仍可继续聊天。成员名单包含发布者和已接受邀请的用户，可作为逐一评价其他参与人的依据。

| REST 接口 | 用途 |
| --- | --- |
| `GET /rooms` | 查看当前用户加入的聊天室，可按返回的 `topicId` 找到对应主题。 |
| `GET /rooms/{roomId}` | 查看聊天室详情，`members` 为成员用户 ID 列表。 |
| `GET /rooms/{roomId}/messages` | 查看房间消息。 |
| `POST /rooms/{roomId}/messages` | 发送消息，文本消息提交 `clientMessageId`、`messageType: text` 和 `content`。 |
| `POST /rooms/{roomId}/messages/{messageId}/recall` | 撤回自己发送的消息。 |

[聊天室接口](../src/main/resources/rest-api/rooms.yaml)

## 5. 参与人评价

发布者和已接受邀请的用户加入同一主题聊天室后，可以逐一评价其他成员，包括发布者。每个主题中，同一个人对同一位成员只能评价一次，双方可以分别评价对方。评价自己会被拒绝，评价未共同参与的用户或重复评价会返回 `409`。

| REST 接口 | 用途 |
| --- | --- |
| `GET /rating-categories` | 公开查询可选评价分类。 |
| `POST /topics/{topicId}/ratings` | 每次提交一位参与人的评价。必填 `toUserId` 和 `score`，评分为 `good`、`neutral` 或 `bad`。可选 `categoryCodes` 和最多 500 个字符的 `comment`。 |
| `GET /users/{userId}/ratings` | 公开分页查看指定用户收到的评价，响应包含评价内容和用户 ID。 |
| `GET /me/rating-summary` | 登录用户查看自己收到的好评、中评、差评和总数，以及好评率、差评率和风险标签。 |

[评价接口](../src/main/resources/rest-api/ratings.yaml) · [评价权限实现](../src/main/java/com/partapp/partservice/web/impl/RatingsControllerImpl.java)

## 6. 到期评价的目标流程与接口现状

| 目标流程 | 当前 REST 行为 |
| --- | --- |
| 发布主题必须设置有效的截止时间。 | `expiresAt` 为可选字段，发布时没有未来时间校验。填写截止时间后，服务端会在到期时拒绝新的接受请求。 |
| 到期后开放主题本身的评价。 | 当前没有以主题本身为对象的评价接口。`POST /topics/{topicId}/ratings` 必须指定 `toUserId`，主题 ID 用来确认双方共同参与的场次。 |
| 到期后开放对所有其他参与人的逐一评价。 | 当前可以逐一评价所有其他聊天室成员。评价接口只校验账号、共同参与和重复评价等条件，主题到期前也能提交。提前关闭同样不是提交评价的前置条件。 |

## 7. 接口调用约定

本文中的路径均相对于 `/part-service/api/v1`。发布、浏览、接受邀请、聊天和提交评价等登录操作使用 `Authorization: Bearer <accessToken>`。成功响应包含 `code`、`message`、`data` 和 `requestId`，业务成功码为 `0`。

主题列表、邀请收件箱和公开评价列表支持 `cursor`、`limit`，默认每页 20 条，可设为 1 至 100 条。当 `data.hasMore` 为 `true` 时，用 `data.nextCursor` 和原有查询条件获取下一页。
