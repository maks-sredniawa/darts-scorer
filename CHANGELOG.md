# Changelog

## [0.9.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.8.0...v0.9.0) (2026-12-15)


### Features

* show the Hub's Visits on its Scoreboard (phase T, checkpoint C) ([5ae2e92](https://github.com/maks-sredniawa/darts-scorer/commit/5ae2e92746d285c1c17fc3a3480be0009494abf0))

## [0.8.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.7.0...v0.8.0) (2026-12-10)


### Features

* let a debug build reach one camera by its address and the others by NSD at once ([134806b](https://github.com/maks-sredniawa/darts-scorer/commit/134806b4ae30dffb3ce4f0fd57c5568637968ec8))
* show the camera segments on a History Visit, and keep a counting segment's selected state ([d74fde7](https://github.com/maks-sredniawa/darts-scorer/commit/d74fde70f23737e635be6f2373f11cdbe141e18f))
* show the Scoreboard on a second screen in the release app (phase T, checkpoint B) ([81039f4](https://github.com/maks-sredniawa/darts-scorer/commit/81039f459d863c5fbc1921170353634124e53eff))
* teach the first Visits on the Visit screen: the Photo advice and its sheet, and a line saying to check each Dart ([8a51012](https://github.com/maks-sredniawa/darts-scorer/commit/8a510127ae97b9d3dfbf4b1439f336e763f903a8))
* try the app on a bundled Sample Photo before the first Visit ([af4e74a](https://github.com/maks-sredniawa/darts-scorer/commit/af4e74a21983e95181f7f5be5a25132530164f38))
* up to three mounted cameras, the main one scoring and switching which one counts ([4838277](https://github.com/maks-sredniawa/darts-scorer/commit/4838277acdbbd80933b3f0526712a4632266248f))


### Bug Fixes

* bring back Pair again and keep focus on Add a mounted camera as its controls change ([08def89](https://github.com/maks-sredniawa/darts-scorer/commit/08def89cf2d27de481bb0102091928038a93d08e))
* decide the check line once when the result is shown, none on No Darts found, and test it ([52f3ced](https://github.com/maks-sredniawa/darts-scorer/commit/52f3ced2c8b51cbfdc650bb80d9e74282daed61e))
* keep two keypad corrections in one Bed from drawing their badges on top of each other ([37e4024](https://github.com/maks-sredniawa/darts-scorer/commit/37e40245334e8fbce8434f8fe3278713283a6c25))
* offer Enter the Score yourself only on the camera that counts ([3b9a5d0](https://github.com/maks-sredniawa/darts-scorer/commit/3b9a5d079899260d3499e1b869789d4f90224836))
* read the Sample on the phone explicitly, track its arrival, and wait for its result ([ad81fc1](https://github.com/maks-sredniawa/darts-scorer/commit/ad81fc1654c809b72a960e978ea59049d1b05708))
* split the short-window empty state 2:3, text to actions, as D14 and the keypad do ([b882ecd](https://github.com/maks-sredniawa/darts-scorer/commit/b882ecd8561074e05f465821bfb3493952ace223))
* start a camera Visit only once its first Photo is stored and read, and tell the Hub of a switch to a camera with no Board ([5f6a65a](https://github.com/maks-sredniawa/darts-scorer/commit/5f6a65a1618aed3ce9dd7edb85a7d28bed2fb6f1))

## [0.7.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.6.1...v0.7.0) (2026-12-10)


### Features

* keep the hub's Visits in the first database, with a remote's History and Photo retention ([1551495](https://github.com/maks-sredniawa/darts-scorer/commit/15514954fe68a209c0930bd8b5c55647a8a0e3c3))
* let a phone be the hub by the Board or its remote, from Settings' Hub and remote ([0b0078d](https://github.com/maks-sredniawa/darts-scorer/commit/0b0078d44dbbd9e8cadbddda4d277751f1b02396))


### Bug Fixes

* announce a History Visit's Photo while it is fetched and when it gives way ([f42860b](https://github.com/maks-sredniawa/darts-scorer/commit/f42860ba0ee9587e914d5af7aff9e7a152e400c3))
* announce History's later-page failure from below the list, and make the schema screen's title a heading ([ef2bc3b](https://github.com/maks-sredniawa/darts-scorer/commit/ef2bc3b211d099e826ff8be3916ebcf43292f3fb))
* apply a push at a higher revision to a Visit the hub already holds ([6e4e955](https://github.com/maks-sredniawa/darts-scorer/commit/6e4e955cf6fcd0d83448150940f95d07b25de7eb))
* ask the hub again for a History Photo when the link is handed over as its Visit opens ([6fd97c3](https://github.com/maks-sredniawa/darts-scorer/commit/6fd97c3c74134384ff90b97f2c2e9383f7ba35f1))
* count a throw once when its VISIT never reaches the remote, and keep the link when the hub cannot store a push ([e3f5f8a](https://github.com/maks-sredniawa/darts-scorer/commit/e3f5f8a8289836eddeae43d4b8d769c7f385b825))
* draw the Hub's screen on a Surface so its text takes onSurface ([ce9712a](https://github.com/maks-sredniawa/darts-scorer/commit/ce9712a6a144445cd0125adb8714803d8a985551))
* forget only the closed History Visit's own Photo, so the next detail's survives the exit animation ([773788d](https://github.com/maks-sredniawa/darts-scorer/commit/773788d0c902f39ca97ca131e989d57f834119f2))
* give the hub screen a Settings button, so a Hub reaches Delete all Photos ([ab48e8e](https://github.com/maks-sredniawa/darts-scorer/commit/ab48e8e40ad5278bf12d27467ca1ca1f20f5cdf0))
* hold one Photo at each position of a Visit with a unique index in schema 1 ([a3b669c](https://github.com/maks-sredniawa/darts-scorer/commit/a3b669c21b0a62fcd29ff7f76b65eb357356015f))
* keep a Remote in its role when it leaves the camera role ([fac7fd3](https://github.com/maks-sredniawa/darts-scorer/commit/fac7fd3c0e2aacd1aa0c1556aec6e8ae78ae8e97))
* keep focus on a control that stays when the hub's, the remote's and the Visit screen's buttons change, and say a denied camera assertively ([285c9fe](https://github.com/maks-sredniawa/darts-scorer/commit/285c9fe8a968b8763c311fef4ba3b1cf606aab46))
* keep only the History Photo on screen on a remote, swept when its detail closes and at start-up ([feed19c](https://github.com/maks-sredniawa/darts-scorer/commit/feed19cbb781f3aac476e19d154140cffccc7e55))
* keep Take a Photo main on a Remote until its Hub says it has a camera ([25319e5](https://github.com/maks-sredniawa/darts-scorer/commit/25319e51eccf630706c8029f96ad5cd407241916))
* let the Remote choose each Visit's id in TAKE and READ, so a VISIT lost in a silent drop never counts the throw twice ([ab6c704](https://github.com/maks-sredniawa/darts-scorer/commit/ab6c70419263dc21c3e7980a84e9f25836567963))
* push the hub or camera role screen only when the restored stack lacks it ([4f8333b](https://github.com/maks-sredniawa/darts-scorer/commit/4f8333b31ee25960433abf2559bca6050a39967d))
* read a remote's hub as still looking until its first status arrives ([43e8b13](https://github.com/maks-sredniawa/darts-scorer/commit/43e8b137db7aa1470eaeec349cc779e4cbf4d22d))
* say no Board found on the hub's last Visit line instead of 0 ([dc9ae80](https://github.com/maks-sredniawa/darts-scorer/commit/dc9ae800c293298db043330f5c7008e1e7b65946))
* show Hub not found when a History Photo's ask gives up on the link ([2ce761e](https://github.com/maks-sredniawa/darts-scorer/commit/2ce761e96c3b94fcb6192b012fbddae706c2d794))
* show the hub screen's controls when it comes back from Settings ([894bcf5](https://github.com/maks-sredniawa/darts-scorer/commit/894bcf5f9ee014800d8b3daf7e28c0ebc75c1129))

## [0.6.1](https://github.com/maks-sredniawa/darts-scorer/compare/v0.6.0...v0.6.1) (2026-12-10)


### Bug Fixes

* **ml:** refuse a training-days list that fences nothing, and amend ADR-0008 for the fence ([7b583e2](https://github.com/maks-sredniawa/darts-scorer/commit/7b583e2d65e2983f6f9634904852bbbf4f228dc5))
* read Photos taken straight on with the keypoint pass again, angled ones with the whole-dart model ([8e921b2](https://github.com/maks-sredniawa/darts-scorer/commit/8e921b2716a52e109d87c6b55749c81a87138b4a))
* start every debug install on the routed second pass, dropping a pass chosen before the route ([575e020](https://github.com/maks-sredniawa/darts-scorer/commit/575e020350806f4b6355c6baffb7a8266db58711))

## [0.6.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.5.0...v0.6.0) (2026-12-09)


### Features

* lock the Mounted camera's focus and exposure on the Board ring, and add Flash for each Photo ([349d425](https://github.com/maks-sredniawa/darts-scorer/commit/349d4259890517b56680a144ee63fc9a22326c5c))


### Bug Fixes

* lock on the ring and set the debug exposure again each time the Mounted camera opens ([ac6e409](https://github.com/maks-sredniawa/darts-scorer/commit/ac6e4099fcc219ca357f48f3dc04706dbb47822f))

## [0.5.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.4.0...v0.5.0) (2026-12-09)


### Features

* let a dragged Dart stay where it is dropped, even beside the app's point ([44dce68](https://github.com/maks-sredniawa/darts-scorer/commit/44dce686b4a926310e231eed5968b8c802144769))
* put a Dart added by a tap on the tap, with its ring ([4238ac9](https://github.com/maks-sredniawa/darts-scorer/commit/4238ac97d35cab7d5ed95d746805be9e947d819f))
* show each Dart's Score beside its number on the Photo ([b862133](https://github.com/maks-sredniawa/darts-scorer/commit/b8621330828cb259e9bf4e16d5ebf307c8883236))

## [0.4.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.3.2...v0.4.0) (2026-12-09)


### Features

* find each Dart whole, tip to flight, with the whole-dart model as the second pass ([53b2543](https://github.com/maks-sredniawa/darts-scorer/commit/53b2543a76909a100b456bc8b2157fddba2600a1))


### Bug Fixes

* name the whole-dart model as adapted on the Credits screen ([19c349c](https://github.com/maks-sredniawa/darts-scorer/commit/19c349ced179cd3cd7f50aca84168450c9ff8b72))
* stop the app crashing when the Mounted camera stops ([5fb408a](https://github.com/maks-sredniawa/darts-scorer/commit/5fb408a2775ec9be2e76467aefed40fa81cffe34))

## [0.3.2](https://github.com/maks-sredniawa/darts-scorer/compare/v0.3.1...v0.3.2) (2026-12-08)


### Bug Fixes

* **ml:** score a find the model reads as not Rear-visible on its Entry heat alone ([0ef48d8](https://github.com/maks-sredniawa/darts-scorer/commit/0ef48d81076e19d1ab27de58a6bd6bc4a27c0ed0))

## [0.3.1](https://github.com/maks-sredniawa/darts-scorer/compare/v0.3.0...v0.3.1) (2026-11-23)


### Bug Fixes

* drop Dart candidates more than 1.8 Board radii from the bull before keeping three ([f52edee](https://github.com/maks-sredniawa/darts-scorer/commit/f52edee00b0b59093ea35f18183683f0ffe100cf))

## [0.3.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.2.1...v0.3.0) (2026-11-23)


### Features

* add the Mounted camera's camera role and the handheld camera ask ([0107d05](https://github.com/maks-sredniawa/darts-scorer/commit/0107d05e4b226ada0455e836b7db3f28782367fc))
* expect CAMERA and the optional camera features in the bundle, and test the pairing payload, store and dim timer ([4776e71](https://github.com/maks-sredniawa/darts-scorer/commit/4776e71262dc2108fe20e2da55935e7a550055f3))
* leave the camera's frames unread once paired ([1d431a1](https://github.com/maks-sredniawa/darts-scorer/commit/1d431a1786403303abe7511f0b933fb919f22e9d))
* pair the two phones and link them over pinned TLS (phase G, C) ([4a55abe](https://github.com/maks-sredniawa/darts-scorer/commit/4a55abee1359fb0b265b8c74b4fa66608110d4c2))
* take the Photo with the mounted camera and score it like a handheld one (phase G, D) ([9f54638](https://github.com/maks-sredniawa/darts-scorer/commit/9f546381321b7f318a03f6e33847416fd08658ae))
* take the Visit's Photo with the mounted camera and score it as a handheld one ([9f54638](https://github.com/maks-sredniawa/darts-scorer/commit/9f546381321b7f318a03f6e33847416fd08658ae))


### Bug Fixes

* dim after pairing from a focused field, disarm on unpair, use a phone's only back camera, and keep bar icons readable below Android 10 ([3c253a9](https://github.com/maks-sredniawa/darts-scorer/commit/3c253a9208177432e1f0165d1ce376055eec1d00))
* drop a failure read from the link's state once the chip moves on, so a stale Pair again leaves no line under Camera not found ([9f54638](https://github.com/maks-sredniawa/darts-scorer/commit/9f546381321b7f318a03f6e33847416fd08658ae))
* follow a 180° turn in the camera's rotation, count TalkBack and keyboard use and the Unpair dialog as activity, and announce pairing changes with focus on the new heading ([081154e](https://github.com/maks-sredniawa/darts-scorer/commit/081154eaa56ec6644e37e1de5abec840fc558de0))
* keep a linked no-Board Photo only on arrival, say a failure only when the chip does not, and move focus to the reading after a mounted capture ([9f54638](https://github.com/maks-sredniawa/darts-scorer/commit/9f546381321b7f318a03f6e33847416fd08658ae))
* keep the pairing code's text in the field's own state, so fast input is not reordered ([ab7082a](https://github.com/maks-sredniawa/darts-scorer/commit/ab7082aa5c38a31ff202122d211d2f02877a624a))
* make the Reading a focus target with a ring, so focus lands on it after a mounted capture ([3114576](https://github.com/maks-sredniawa/darts-scorer/commit/3114576949cc7a5d2d66ce87187a23f9a8875824))
* **ml:** leave a gate session's Visits out of evaluate-marked, and read only gate sessions through --session ([ff3fc16](https://github.com/maks-sredniawa/darts-scorer/commit/ff3fc16200c3fbca3d382beddd5b626832986e16))
* record the camera-role CAMERA ask, so a permanent denial there sends Take a Photo straight to the banner ([0926a94](https://github.com/maks-sredniawa/darts-scorer/commit/0926a944fb7f445e4eee2ccf63edd66d922909a8))
* say the Photo could not be saved on this phone when writing it fails, and match the Polish capture line to the reading one ([fbbc9ef](https://github.com/maks-sredniawa/darts-scorer/commit/fbbc9ef86bfe26c8d6b337a7186fd5b44cd62342))
* state the no-Board keep rule once, at its guard, and point to phase-G §5 elsewhere ([283e3db](https://github.com/maks-sredniawa/darts-scorer/commit/283e3db4292c81d0397a8ec3def912ea92af9d61))

## [0.2.1](https://github.com/maks-sredniawa/darts-scorer/compare/v0.2.0...v0.2.1) (2026-11-22)


### Performance Improvements

* read Photos on 2 threads, the count R2 settled on ([9dfd2bb](https://github.com/maks-sredniawa/darts-scorer/commit/9dfd2bb447a1e27bbc09b559d0b677a09625ca4a))

## [0.2.0](https://github.com/maks-sredniawa/darts-scorer/compare/v0.1.0...v0.2.0) (2026-11-22)


### Features

* correct a Dart on a keypad, add and remove Darts, and enter a Visit by hand ([54aadaa](https://github.com/maks-sredniawa/darts-scorer/commit/54aadaa3598a1c4a9e32717568133ed213f01bb4))
* draw Dart markers as a thin ring with the number beside it, so the dart tip stays visible ([3189d7a](https://github.com/maks-sredniawa/darts-scorer/commit/3189d7a1b9bd0b707a9f715f7ef67b4e9f16f7ac))
* find the Board and Darts on the phone with a Kotlin port of locate() on LiteRT ([aa4339c](https://github.com/maks-sredniawa/darts-scorer/commit/aa4339cf9948e48af5389d769205eb21cdeebd13))
* keep each marked Visit in the debug build, and pull them with scripts/pull-marked.py ([da9b888](https://github.com/maks-sredniawa/darts-scorer/commit/da9b88878f40fdc845ad3ab4041763c00f4fec09))
* lift a dragged Dart's ring 72 dp above the finger, with a longer crosshair that leaves its centre clear ([48c8353](https://github.com/maks-sredniawa/darts-scorer/commit/48c8353cd6a1429d2f8903a0f1e26c939ce6aea8))
* long-press a Dart's ring and move it onto the tip, keeping the model's point ([8b6a663](https://github.com/maks-sredniawa/darts-scorer/commit/8b6a6638f1f66e58ee6d428ae96ec50344a70488))
* make a Visit up to three Darts with Misses to check, and score marked Visits the same way ([8fd984a](https://github.com/maks-sredniawa/darts-scorer/commit/8fd984a4464b9de039e426bc986856c8f9472ca3))
* move the tabs to a rail and drop the Visit title in a short window, so the Photo gets the height ([ae51c77](https://github.com/maks-sredniawa/darts-scorer/commit/ae51c77b08bbbe55384e8690b1afefd3620fdf24))
* score a Visit from one Photo of the Board ([6883611](https://github.com/maks-sredniawa/darts-scorer/commit/6883611a980658472d6f8c59fc40ee39ed8736b9))
* **support:** adopt the shared Help and feedback from android-starter ([d3c8174](https://github.com/maks-sredniawa/darts-scorer/commit/d3c8174610df8b5aab3838228d64146266906d60))
* **support:** link licence terms and show licence names on Credits ([c1eee10](https://github.com/maks-sredniawa/darts-scorer/commit/c1eee103788f5939d720a11833a103826f0d922a))
* **support:** open Credits with the people who made the app ([971f402](https://github.com/maks-sredniawa/darts-scorer/commit/971f4027e42ee858ceee84fba26fbd026045d5a1))
* **support:** re-sync Help and feedback with android-starter's address row and copy ([2fdd101](https://github.com/maks-sredniawa/darts-scorer/commit/2fdd10192ec53f09d816c666e03e30e6c014980f))
* the Fan launcher mark on a brass and charcoal palette ([7f84cd2](https://github.com/maks-sredniawa/darts-scorer/commit/7f84cd274a906afda8b9adaa828bc849bc9ff9ed))
* zoom and pan the Photo through accessibility actions, with no drag needed ([51eb964](https://github.com/maks-sredniawa/darts-scorer/commit/51eb964883173253e3eb6d1c07b7d51c8f49dc02))
* zoom and pan the Visit's Photo to check each Dart, with pinch and double-tap ([e3b9ef0](https://github.com/maks-sredniawa/darts-scorer/commit/e3b9ef085e6e8954aae522fc17d9912e8844c742))


### Bug Fixes

* close up the Dart numbers after Remove Dart, and put an undone Dart back in its place ([4f7adb2](https://github.com/maks-sredniawa/darts-scorer/commit/4f7adb23cfb29401867ac7c299a0a0e3f64e4b1e))
* credit pthreadpool, FP16 and FXdiv, and close LiteRT on a model it refuses ([86feef4](https://github.com/maks-sredniawa/darts-scorer/commit/86feef484a5d442d3546651d69a967cb9c10fc50))
* drop the deleted backup screen from the edge-to-edge scenes ([f280ce5](https://github.com/maks-sredniawa/darts-scorer/commit/f280ce52af14d1b55f1356b6f5c44121dd5d1058))
* focus the committed Dart's chip after a tap takes over a filled Miss, and the Miss a tap would take when its keypad is closed with three shown ([ac344a9](https://github.com/maks-sredniawa/darts-scorer/commit/ac344a935de147501685fddf336197700bea0dc9))
* give a stack an older build saved with Settings at its root its Visit back ([1feaeec](https://github.com/maks-sredniawa/darts-scorer/commit/1feaeec9c80c8b6f4952fae1e1dcf4e17afbf14f))
* give the rail no insets of its own, since the shell's Row already pads the cutout ([fce3724](https://github.com/maks-sredniawa/darts-scorer/commit/fce3724b7715e3674731b87b1e601f7327abeb09))
* keep a camera Photo the sweep raced, count each Photo once across process death, and survive a model failure ([a5085df](https://github.com/maks-sredniawa/darts-scorer/commit/a5085dfe86e97b290d6c8e51adcb4883bf04cdbb))
* keep a held ring one radius inside the Photo, so near the top the lift shortens instead of leaving the board ([999dbac](https://github.com/maks-sredniawa/darts-scorer/commit/999dbaccb2fdc8c842223d7f206bd8bd8cd300c9))
* keep a Miss set or added by hand on the Photo, drawn hollow ([266a5a8](https://github.com/maks-sredniawa/darts-scorer/commit/266a5a8d8f963474b4b223f6633cc2d7cf0e5724))
* keep the Visit on screen whenever the Visit screen stops, one record per Photo ([571d792](https://github.com/maks-sredniawa/darts-scorer/commit/571d79281d662972521b00784b8dd3ae859430c0))
* keep the Visit when Settings is opened, and return to it on Back ([f6a2f80](https://github.com/maks-sredniawa/darts-scorer/commit/f6a2f807898946ac1c7c804d033612e44994723f))
* lift a held ring at once on a still hold, before any touch event arrives ([9bb6657](https://github.com/maks-sredniawa/darts-scorer/commit/9bb6657bf7c22030880c6c191ea144912c8ce3ea))
* **ml:** freeze only the BatchNorms --init loaded with train --freeze-norm, and refuse --freeze-norm without --init in train() ([0e9b484](https://github.com/maks-sredniawa/darts-scorer/commit/0e9b48420bdc20eff8fec0aa6be9c4294a561291))
* move a Dart's ring with the finger, and snap back only where it scores the app's reading ([6f5bc65](https://github.com/maks-sredniawa/darts-scorer/commit/6f5bc65397f84d775ce4d248870507d1c4a7c565))
* name the keypad's groups for TalkBack, wrap its labels, outline its keys, and return focus to Enter the Score yourself ([502531b](https://github.com/maks-sredniawa/darts-scorer/commit/502531b52eac179c2885338d6bf68da0c4b72f3e))
* name the removed Dart's Score in the snackbar, since its number now passes to the next Dart ([767f4f6](https://github.com/maks-sredniawa/darts-scorer/commit/767f4f66a53b6351993974866c84cf7c2aa3f851))
* name the removed Dart's Score in words in the Undo snackbar, so TalkBack reads it as elsewhere ([47b2abf](https://github.com/maks-sredniawa/darts-scorer/commit/47b2abf3e988ca576f7db75ba110c759b6d00117))
* never inset a held ring past the Board's rim, so a tightly framed or zoomed Photo keeps every bed reachable ([4d30721](https://github.com/maks-sredniawa/darts-scorer/commit/4d30721b41471d630c8834bc094c54a7b460181f))
* open a Dart from a tap anywhere on its number badge, placed once for drawing and tapping ([0258582](https://github.com/maks-sredniawa/darts-scorer/commit/0258582201a080abf79ef5f179831a84da070219))
* pad the rail for a side cutout only, not the top one the Scaffold already cleared ([c03a590](https://github.com/maks-sredniawa/darts-scorer/commit/c03a5909adabb0af47d9537a5cf9ca41a4571b74))
* read a held ring's lift once per frame so a still hold always reaches full height, and trim KDoc that restates phase-1 §3 ([a1ca68f](https://github.com/maks-sredniawa/darts-scorer/commit/a1ca68f387de458a54e674f5e926bfee1e269380))
* read each keypad key's own position to TalkBack ([5070634](https://github.com/maks-sredniawa/darts-scorer/commit/507063449f475d045ccb5cf5e0f92bba1c34c5e3))
* **scripts:** match whole string fields and check the base strings in aab-locale ([97e8108](https://github.com/maks-sredniawa/darts-scorer/commit/97e8108f294f600ef7631eb7e640d8aea8e565f0))
* scroll the whole Visit screen when it does not fit, mark keyboard focus, and give the empty title a heading ([ec1e5ab](https://github.com/maks-sredniawa/darts-scorer/commit/ec1e5ab66d068b1331ac807770d9f8398b72e630))
* store Photos in sRGB and read colour-profiled Photos as sRGB in ml, so phone and laptop agree ([1389de8](https://github.com/maks-sredniawa/darts-scorer/commit/1389de842ac13edcefb75afe51ee60631159dc7b))
* **support:** keep the helpers heading in release builds ([7a96a32](https://github.com/maks-sredniawa/darts-scorer/commit/7a96a3220b4f02b4abaab8c97dedf360e4dfb0ad))
* **support:** say when the language report finds no mail app, and keep the licence screen safe ([08ba11f](https://github.com/maks-sredniawa/darts-scorer/commit/08ba11f0a05604e7a3841099de7d0c7a505483e6))

## Changelog

Nothing released yet.
