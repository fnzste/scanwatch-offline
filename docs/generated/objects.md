# WPP-Objekte (automatisch extrahiert)

Feldreihenfolge = Lesereihenfolge in `initWithBytes`. Alle Werte Big-Endian.
Arrays/Strings: 1 Byte Anzahl bzw. Länge vorweg.

## AccelerometerValues — Typ 2525 (0x09DD)

- `x`: Short
- `y`: Short
- `z`: Short

## AccountKey — Typ 309 (0x0135)

- `id`: UnsignedInt
- `secret`: String

## AcqFreq — Typ 2393 (0x0959)

- `value`: UnsignedInt

## ActivityLap — Typ 2436 (0x0984)

- `value`: Byte

## ActivityPause — Typ 2438 (0x0986)

- `value`: Byte

## ActivitySubcategory — Typ 2409 (0x0969)

- `value`: Short

## Adc — Typ 522 (0x020A)

- `cmd`: Byte
- `bank`: Byte
- `adc`: Byte
- `val`: UnsignedInt
- `sample`: UnsignedInt
- `rc`: Byte

## AdvKey — Typ 310 (0x0136)

- `secret`: String

## Alarm — Typ 1298 (0x0512)

- `hour`: UnsignedByte
- `minute`: UnsignedByte
- `wday`: UnsignedByte
- `mday`: UnsignedByte
- `month`: UnsignedByte
- `year`: UnsignedByte
- `span`: UnsignedByte

## AlarmEnabled — Typ 2329 (0x0919)

- `state`: UnsignedByte

## AlarmId — Typ 294 (0x0126)

- `id`: UnsignedByte

## AlarmSetSimple — Typ 1291 (0x050B)

- `hour`: UnsignedByte
- `minute`: UnsignedByte

## AlgoParam — Typ 2489 (0x09B9)

- `id`: Short
- `value`: Int

## AlgorithmVersion — Typ 329 (0x0149)

- `type`: Int
- `version`: Int

## AltimeterCompensation — Typ 2432 (0x0980)

- `val`: Int

## AmazonAuth — Typ 2382 (0x094E)

- `authCode`: String
- `clientId`: String
- `redirectUri`: String

## AmazonCodeChallenge — Typ 2384 (0x0950)

- `productId`: String
- `serialNumber`: String
- `codeChallenge`: String

## AncsConfig — Typ 2347 (0x092B)

- `type`: UnsignedByte
- `status`: UnsignedByte

## AncsStatus — Typ 2346 (0x092A)

- `status`: UnsignedByte

## AnsConfig — Typ 2361 (0x0939)

- `type`: UnsignedByte
- `status`: UnsignedByte

## AnsStatus — Typ 2360 (0x0938)

- `status`: UnsignedByte

## AppProbe — Typ 298 (0x012A)

- `os`: UnsignedByte
- `app`: UnsignedByte
- `version`: UnsignedInt

## AppProbeOsVersion — Typ 2344 (0x0928)

- `osVersion`: UnsignedShort

## As6221MeasureResult — Typ 2488 (0x09B8)

- `tempQ7`: Short
- `integer`: Short
- `fraction`: Short

## AssocToken — Typ 284 (0x011C)

- `token`: String

## Audiotest — Typ 520 (0x0208)

- `cmd`: Byte
- `volume1`: Byte
- `volume2`: Byte
- `result`: Byte
- `rc`: Byte

## Backlight — Typ 514 (0x0202)

- `cmd`: Byte
- `value`: Byte
- `rc`: Byte

## BatteryPercent — Typ 263 (0x0107)

- `percent`: UnsignedShort

## BatteryStateOpt — Typ 2388 (0x0954)

- `value`: UnsignedInt

## BatteryStatus — Typ 1284 (0x0504)

- `batteryPercent`: UnsignedByte
- `batteryState`: UnsignedByte
- `batteryMv`: UnsignedInt
- `reserved`: UnsignedInt

## BatteryStatusSamples — Typ 2434 (0x0982)

- `nbSamples`: UnsignedShort
- `values`: UnsignedShortArray

## BatteryVoltageMv — Typ 292 (0x0124)

- `voltageMv`: Short

## BleIrk — Typ 2519 (0x09D7)

- `bytes`: UnsignedByteArray

## BleLinkStatus — Typ 2318 (0x090E)

- `mode`: UnsignedByte
- `request`: UnsignedByte

## BleShellChallenge — Typ 2423 (0x0977)

- `challenge`: ByteArray

## Boolean — Typ 2474 (0x09AA)

- `value`: UnsignedByte

## BootstrapRedirect — Typ 2467 (0x09A3)

- `wsErrorCode`: UnsignedInt
- `httpsSubdomain`: String
- `wppsSubdomain`: String
- `domain`: String

## BreatheParam — Typ 2476 (0x09AC)

- `id`: UnsignedByte
- `value`: UnsignedInt

## Bssid — Typ 266 (0x010A)

- `octet`: UnsignedByteArray

## CacheType — Typ 2408 (0x0968)

- `type`: UnsignedByte

## CalibrationPoint — Typ 2352 (0x0930)

- `pointIdx`: UnsignedByte
- `reference`: Int
- `value`: Int

## CalibrationSession — Typ 2332 (0x091C)

- `param0`: UnsignedInt
- `param1`: UnsignedInt

## CalibrationType — Typ 2351 (0x092F)

- `type`: UnsignedByte

## Calories — Typ 2391 (0x0957)

- `value`: Int

## CaptureSct01 — Typ 304 (0x0130)

- `tamb`: Int
- `tbody`: IntArray

## CartridgeExpiryDate — Typ 2492 (0x09BC)

- `effectiveExpiryDate`: UnsignedLong
- `printedExpiryDate`: UnsignedLong

## CborData — Typ 2381 (0x094D)

- `buf`: ByteArray

## CertDer — Typ 2468 (0x09A4)

- `data`: ByteArray

## ChallengeRequest — Typ 2422 (0x0976)

- `value`: UnsignedByte

## CleansingModeStart — Typ 2503 (0x09C7)

- `mode`: UnsignedByte

## CleansingModeStatus — Typ 2504 (0x09C8)

- `status`: UnsignedByte
- `timeoutWaitMixtureSec`: UnsignedInt
- `timeoutCleansingOngoingSec`: UnsignedInt

## ClockDisplaySetting — Typ 2317 (0x090D)

- `state`: UnsignedByte
- `level`: UnsignedByte

## Cmderror — Typ 272 (0x0110)

- `cmd`: UnsignedShort
- `err`: Int

## Color — Typ 2315 (0x090B)

- `red`: UnsignedShort
- `green`: UnsignedShort
- `blue`: UnsignedShort
- `white`: UnsignedShort

## ColorHsl — Typ 2322 (0x0912)

- `hue`: UnsignedShort
- `saturation`: UnsignedByte
- `luminosity`: UnsignedByte

## ColorHsv — Typ 2323 (0x0913)

- `hue`: UnsignedShort
- `saturation`: UnsignedByte
- `value`: UnsignedByte

## ColorRgb — Typ 2324 (0x0914)

- `red`: UnsignedShort
- `green`: UnsignedShort
- `blue`: UnsignedShort

## CommSupport — Typ 288 (0x0120)

- `support`: UnsignedByte

## ConnectReason — Typ 280 (0x0118)

- `reason`: UnsignedShort

## ConnectResultExt — Typ 273 (0x0111)

- `key`: Int
- `valInt`: Int
- `valStr`: String

## ConsumableStatus — Typ 2478 (0x09AE)

- `state`: UnsignedInt

## CovidEbidEcc — Typ 2456 (0x0998)

- `epoch`: UnsignedInt
- `ebid`: UnsignedLong
- `ecc`: UnsignedByte

## CovidHelloReport — Typ 2458 (0x099A)

- `ebid`: UnsignedLong
- `timeCollectedOnDevice`: UnsignedInt
- `timeFromHelloMessage`: UnsignedInt
- `hmac`: ByteArray
- `rssi`: Byte
- `ecc`: UnsignedByte

## CovidStatusAtRisk — Typ 2457 (0x0999)

- `lastExposureTimeframe`: UnsignedInt
- `atRisk`: Byte

## CustoScreenMetadata — Typ 328 (0x0148)

- `userid`: UnsignedInt
- `startTs`: UnsignedInt
- `endTs`: UnsignedInt
- `id`: UnsignedInt
- `displayStyle`: UnsignedByte
- `msg`: String

## CustomizationIdGet — Typ 2357 (0x0935)

- `identifier`: UnsignedInt

## CustomizationIdSet — Typ 2358 (0x0936)

- `identifier`: UnsignedInt

## CycleTrackingCycle — Typ 2510 (0x09CE)

- `start`: UnsignedInt
- `confirmedStart`: UnsignedInt
- `confirmedEnd`: UnsignedInt
- `predictedPeriodStart`: UnsignedInt
- `predictedPeriodEnd`: UnsignedInt
- `predictedOvulationStart`: UnsignedInt
- `predictedOvulationEnd`: UnsignedInt

## CycleTrackingMenstruationStart — Typ 2512 (0x09D0)

- `timestamp`: UnsignedInt

## Dac — Typ 523 (0x020B)

- `cmd`: Byte
- `bank`: Byte
- `dac`: Byte
- `val`: UnsignedInt
- `rc`: Byte

## DblibDump — Typ 283 (0x011B)

- `buf`: String

## DebugDumpAnchor — Typ 2424 (0x0978)

- `value`: UnsignedInt

## DebugDumpData — Typ 285 (0x011D)

- `buf`: ByteArray

## DebugDumpFormat — Typ 301 (0x012D)

- `value`: UnsignedByte

## DebugDumpIgnoreData — Typ 293 (0x0125)

- `reason`: UnsignedInt

## DebugDumpMask — Typ 286 (0x011E)

- `mask`: UnsignedInt

## DebugDumpType — Typ 287 (0x011F)

- `type`: UnsignedInt
- `size`: UnsignedInt

## DemoStart — Typ 1293 (0x050D)

- `type`: UnsignedByte
- `timestamp`: UnsignedInt

## DeviceChallengeReply — Typ 2499 (0x09C3)

- `platformRandom`: ByteArray
- `deviceRandom`: ByteArray
- `signatureAlgoId`: UnsignedInt

## DeviceChallengeRequest — Typ 2498 (0x09C2)

- `platformRandom`: ByteArray

## DeviceChallengeSignature — Typ 2500 (0x09C4)

- `data`: ByteArray

## DeviceStatus — Typ 2513 (0x09D1)

- `value`: UnsignedInt

## DigitalCrownMotionDelta — Typ 2445 (0x098D)

- `x`: Short
- `y`: Short

## DigitalCrownResolutionParams — Typ 2446 (0x098E)

- `x`: UnsignedByte
- `y`: UnsignedByte

## DigitalCrownScaleFactor — Typ 2507 (0x09CB)

- `numerator`: UnsignedShort
- `denominator`: UnsignedShort

## DispBehavior0 — Typ 2341 (0x0925)

- `behavior`: UnsignedByte

## DispPrefs0 — Typ 2340 (0x0924)

- `gui`: UnsignedByte

## Distance — Typ 2392 (0x0958)

- `value`: Int

## Dump — Typ 531 (0x0213)

- `dev`: UnsignedByte
- `offset`: UnsignedInt
- `len`: UnsignedInt

## Duration — Typ 2395 (0x095B)

- `value`: Int

## EcgWaveItvl — Typ 2475 (0x09AB)

- `qt`: UnsignedShort
- `qtc`: UnsignedShort
- `pq`: UnsignedShort
- `qrs`: UnsignedShort

## EndTime — Typ 2419 (0x0973)

- `value`: Int

## EventV1Deprecated — Typ 2378 (0x094A)

- `time`: Int
- `userid`: UnsignedInt
- `type`: UnsignedByte
- `data`: UnsignedInt

## EventV2 — Typ 2473 (0x09A9)

- `type`: UnsignedInt
- `epoch`: UnsignedInt
- `userid`: UnsignedInt

## FaceMode — Typ 2412 (0x096C)

- `value`: Byte

## FactoryMode — Typ 2425 (0x0979)

- `mode`: UnsignedInt

## FactoryResetMode — Typ 302 (0x012E)

- `mode`: Int

## FactoryState — Typ 300 (0x012C)

- `value`: UnsignedByte

## FactoryTestDsc — Typ 2501 (0x09C5)

- `type`: UnsignedByte
- `status`: UnsignedByte
- `arg`: UnsignedInt

## FeatureMask — Typ 307 (0x0133)

- `mask`: UnsignedInt

## FeatureTags — Typ 2517 (0x09D5)

- `startTime`: UnsignedInt
- `endTime`: UnsignedInt
- `id`: UnsignedShort
- `status`: UnsignedShort

## FeatureTagsDeprecated — Typ 2460 (0x099C)

- `id`: UnsignedShort
- `startTime`: UnsignedInt
- `endTime`: UnsignedInt

## FirmwareVersion — Typ 330 (0x014A)

- `version`: Int

## FluxSensorMeasureResult — Typ 2497 (0x09C1)

- `valueUv`: Int
- `valueAdc`: Int

## FwChunk — Typ 2416 (0x0970)

- `offset`: UnsignedInt
- `packet`: ByteArray

## FwChunkCrc — Typ 2417 (0x0971)

- `offset`: UnsignedInt
- `size`: UnsignedInt
- `crc`: UnsignedInt

## FwChunkRequest — Typ 2415 (0x096F)

- `version`: UnsignedInt
- `offset`: UnsignedInt
- `size`: UnsignedInt
- `percent`: UnsignedByte
- `packetMaxSize`: UnsignedByte

## FwInfo — Typ 2414 (0x096E)

- `version`: UnsignedInt
- `size`: UnsignedInt
- `crc`: UnsignedInt
- `sha1`: UnsignedByteArray

## GlanceStatus — Typ 2426 (0x097A)

- `status`: UnsignedByte

## GlyphId — Typ 2396 (0x095C)

- `unicode`: UnsignedInt

## Gpio — Typ 516 (0x0204)

- `cmd`: Byte
- `bank`: Byte
- `gpio`: Byte
- `mode`: Byte
- `state`: Byte
- `rc`: Byte

## GreentegIntegrationFactor — Typ 2518 (0x09D6)

- `value`: Int

## GreentegParameter — Typ 2524 (0x09DC)

- `type`: UnsignedByte
- `value`: Int
- `factory`: UnsignedByte

## GreentegSensitivityBin — Typ 2506 (0x09CA)

- `reelChar`: String

## HandsMove — Typ 1292 (0x050C)

- `hand`: UnsignedByte
- `nbSteps`: Short

## Heartrate — Typ 2452 (0x0994)

- `heartrate`: UnsignedByte

## Hmac — Typ 2459 (0x099B)

- `val`: ByteArray

## HomeScreen — Typ 2355 (0x0933)

- `id`: UnsignedByte

## HrAs7000 — Typ 2343 (0x0927)

- `tid`: UnsignedByte
- `heartrate`: UnsignedByte
- `quality`: UnsignedByte
- `ledCurrent`: UnsignedShort
- `ntcRaw`: UnsignedShort
- `gsr`: UnsignedShort
- `nrfTmp`: UnsignedShort
- `adxlTmp`: Short
- `tiaAvg`: UnsignedShort
- `ofeAvg`: UnsignedShort

## HrAs7000Status — Typ 2375 (0x0947)

- `status`: UnsignedByte

## HrAs7000Stop — Typ 2342 (0x0926)

- `stop`: UnsignedByte

## HrAutoAlgo — Typ 314 (0x013A)

- `mode`: UnsignedByte

## IapWci — Typ 534 (0x0216)

- `status`: UnsignedByte
- `security`: UnsignedByte
- `ssid`: String
- `passphrase`: String

## Id — Typ 325 (0x0145)

- `value`: UnsignedInt

## Ifsettings — Typ 269 (0x010D)

- `cmd`: Byte
- `rc`: Byte
- `flags`: Int

## Ifstate — Typ 271 (0x010F)

- `cmd`: Byte
- `rc`: Byte
- `iface`: Byte
- `state`: UnsignedShort

## ImageData — Typ 2398 (0x095E)

- `data`: ByteArray

## ImageMetadata — Typ 2397 (0x095D)

- `type`: UnsignedByte
- `width`: UnsignedByte
- `height`: UnsignedByte

## InactivityCfg — Typ 2477 (0x09AD)

- `fromHour`: UnsignedByte
- `fromMinute`: UnsignedByte
- `toHour`: UnsignedByte
- `toMinute`: UnsignedByte
- `wday`: UnsignedByte

## InfoType — Typ 2394 (0x095A)

- `value`: UnsignedByte

## Int32 — Typ 535 (0x0217)

- `val`: Int

## Ip — Typ 265 (0x0109)

- `octet`: String

## IpSettings — Typ 261 (0x0105)

- `ip`: ByteArray
- `mask`: UnsignedInt
- `gatewayIp`: ByteArray
- `dnsIp`: ByteArray
- `proxyIp`: ByteArray
- `proxyPort`: UnsignedShort

## IsCartridgeInserted — Typ 2484 (0x09B4)

- `isCartridgeInserted`: UnsignedByte

## IsHoodOpened — Typ 2485 (0x09B5)

- `isHoodOpened`: UnsignedByte

## Key — Typ 2455 (0x0997)

- `val`: ByteArray

## LampState — Typ 2316 (0x090C)

- `state`: UnsignedByte

## LapNb — Typ 2387 (0x0953)

- `hour`: Int
- `minute`: Int
- `tracker`: Int

## Lcd — Typ 515 (0x0203)

- `cmd`: Byte
- `value`: Byte
- `rc`: Byte

## LightSensorReply — Typ 2356 (0x0934)

- `value`: UnsignedInt
- `type`: Int

## LiveHr — Typ 2369 (0x0941)

- `hr`: UnsignedByte

## LocalNotification — Typ 2472 (0x09A8)

- `id`: UnsignedInt
- `status`: UnsignedByte

## LocaleSet — Typ 289 (0x0121)

- `locale`: String

## LuminosityLevel — Typ 2359 (0x0937)

- `mode`: UnsignedByte
- `level`: UnsignedByte

## Mac — Typ 1043 (0x0413)

- `mac`: String

## MacBytes — Typ 2483 (0x09B3)

- `mac`: UnsignedByteArray

## Max8614xChannelConfig — Typ 2481 (0x09B1)

- `channelId`: UnsignedByte
- `ledValue`: UnsignedByte
- `ledRange`: UnsignedByte
- `adcRange`: UnsignedByte

## Max8614xChannelStats — Typ 2480 (0x09B0)

- `channelId`: UnsignedByte
- `acAdc`: UnsignedInt
- `acCurrentPa`: UnsignedInt
- `dcAdc`: UnsignedInt
- `dcCurrentPa`: UnsignedInt

## Max8614xFactoryStats — Typ 2444 (0x098C)

- `acRed`: UnsignedInt
- `acRedPa`: UnsignedInt
- `dcRed`: UnsignedInt
- `dcRedPa`: UnsignedInt
- `acIr`: UnsignedInt
- `acIrPa`: UnsignedInt
- `dcIr`: UnsignedInt
- `dcIrPa`: UnsignedInt
- `acGreen`: UnsignedInt
- `acGreenPa`: UnsignedInt
- `dcGreen`: UnsignedInt
- `dcGreenPa`: UnsignedInt
- `r`: UnsignedInt
- `ledValueRed`: UnsignedByte
- `ledRangeRed`: UnsignedByte
- `adcRangeRed`: UnsignedByte
- `ledValueIr`: UnsignedByte
- `ledRangeIr`: UnsignedByte
- `adcRangeIr`: UnsignedByte
- `ledValueGreen`: UnsignedByte
- `ledRangeGreen`: UnsignedByte
- `adcRangeGreen`: UnsignedByte

## Max8614xFactoryStatsParams — Typ 2447 (0x098F)

- `mode`: UnsignedByte
- `led1`: UnsignedByte
- `led2`: UnsignedByte
- `led3`: UnsignedByte

## Max8614xR — Typ 2482 (0x09B2)

- `value`: UnsignedInt

## Max86173ChannelStats — Typ 2505 (0x09C9)

- `tag`: UnsignedShort
- `channelName`: String
- `avgPaperma`: Int
- `avgAdc`: Int
- `stdAdc`: UnsignedInt
- `ledValue`: UnsignedShort
- `adcRange`: UnsignedByte
- `ledRange`: UnsignedByte
- `agcChanges`: UnsignedByte

## Max8617xChannelStats — Typ 2486 (0x09B6)

- `channelId`: UnsignedByte
- `channelName`: String
- `stdAdc`: UnsignedInt
- `stdCurrentPa`: UnsignedInt
- `avgAdc`: Int
- `avgCurrentPa`: Int
- `ledValue`: UnsignedShort
- `adcRange`: UnsignedByte

## Max8619xChannelStats — Typ 2528 (0x09E0)

- `mode`: String
- `channelId`: UnsignedByte
- `channelName`: String
- `avgAdc`: Int
- `stdAdc`: UnsignedInt
- `ledCurrentMA`: UnsignedShort
- `adcRange`: UnsignedByte
- `ledRange`: UnsignedByte
- `avgPaperma`: Int
- `channelTint`: UnsignedByte

## Mcp3422MeasureResult — Typ 2487 (0x09B7)

- `valueUv`: Int
- `valueAdc`: Int

## McuId — Typ 311 (0x0137)

- `high`: UnsignedInt
- `low`: UnsignedInt

## MeasureCategory — Typ 2427 (0x097B)

- `value`: Short

## MeasureLiveAppStatus — Typ 2463 (0x099F)

- `appLiveScreenDisplayed`: UnsignedByte

## MeasureLiveEcg — Typ 2429 (0x097D)

- `samples`: ByteArray

## MeasureLiveMeta — Typ 2428 (0x097C)

- `timeWindow`: Int

## MeasureProcessStep — Typ 2435 (0x0983)

- `step`: Int
- `stepParam`: Int

## MeasureStopReason — Typ 2430 (0x097E)

- `value`: Int

## MoveHands — Typ 2491 (0x09BB)

- `value`: UnsignedByte

## MtuAttBle — Typ 2450 (0x0992)

- `mtu`: UnsignedShort

## MtuTls — Typ 2449 (0x0991)

- `mtu`: UnsignedShort

## MtuWpp — Typ 2448 (0x0990)

- `maxRecvSize`: UnsignedShort

## Name — Typ 1300 (0x0514)

- `str`: String

## NbAlarm — Typ 295 (0x0127)

- `nb`: UnsignedByte

## NetupdateProgress — Typ 1040 (0x0410)

- `percent`: UnsignedByte

## NetupdateResult — Typ 1041 (0x0411)

- `rc`: UnsignedByte

## No2Cal — Typ 2383 (0x094F)

- `cmd`: UnsignedByte
- `timestamp`: UnsignedInt
- `reserved1`: UnsignedInt
- `reserved2`: UnsignedInt

## No2CalMeasure — Typ 2385 (0x0951)

- `timestamp`: Int
- `no2Level`: Int
- `rhtT`: Int
- `rhtRh`: Int

## NotificationAppDisplayInfo — Typ 2405 (0x0965)

- `mode`: UnsignedByte
- `display`: UnsignedByte
- `fieldsOrder`: ByteArray

## NotificationAppHashIdCrc32 — Typ 2407 (0x0967)

- `hashId`: UnsignedInt

## NotificationAppHashIdVersion — Typ 2406 (0x0966)

- `version`: UnsignedByte

## NotificationAppId — Typ 2404 (0x0964)

- `id`: String

## NotificationAppInfo — Typ 2403 (0x0963)

- `name`: String
- `category`: UnsignedByte

## NotificationsDisplayState — Typ 2471 (0x09A7)

- `status`: UnsignedByte

## Null — Typ 256 (0x0100)

- (komplexes Layout, Quelle prüfen)

## Pace — Typ 2411 (0x096B)

- `value`: Int

## PauseState — Typ 2439 (0x0987)

- `value`: Byte
- `startTime`: Int
- `sum`: Int

## Percentile — Typ 2433 (0x0981)

- `val`: UnsignedByte

## Perso — Typ 517 (0x0205)

- `cmd`: Byte
- `key`: String
- `val1`: String
- `val2`: String
- `val3`: String
- `rc`: Byte

## PlsReturnCode — Typ 296 (0x0128)

- `err`: Int
- `total`: Int
- `free`: Int
- `used`: Int

## PlsStation — Typ 297 (0x0129)

- `id`: UnsignedShort
- `timestamp`: UnsignedInt

## PressureTemperature — Typ 2431 (0x097F)

- `pressure`: Int
- `temperature`: Int
- `calibCoefs`: UnsignedIntArray

## ProbeChallenge — Typ 290 (0x0122)

- `mac`: String
- `challenge`: ByteArray

## ProbeChallengeResponse — Typ 291 (0x0123)

- `answer`: ByteArray

## ProbeReply — Typ 257 (0x0101)

- `vid`: UnsignedShort
- `pid`: UnsignedShort
- `name`: String
- `mac`: String
- `secret`: String
- `hardVersion`: UnsignedInt
- `mfgId`: String
- `blVersion`: UnsignedInt
- `softVersion`: UnsignedInt
- `rescueVersion`: UnsignedInt

## ProgramSetting — Typ 2326 (0x0916)

- `setting`: UnsignedByte
- `data`: String

## ProgramType — Typ 2327 (0x0917)

- `program`: UnsignedByte
- `subProgram`: UnsignedInt

## PushButtonTestParameter — Typ 2526 (0x09DE)

- `timeout`: Short
- `gpioStr`: String

## PushButtonTestStatus — Typ 2527 (0x09DF)

- `status`: Byte

## RawDataCmd — Typ 331 (0x014B)

- `cmd`: UnsignedByte

## RawDataReadMode — Typ 2402 (0x0962)

- `value`: UnsignedInt

## RawDataStreamControl — Typ 2400 (0x0960)

- `cmd`: UnsignedInt

## RebootOptional — Typ 2443 (0x098B)

- `value`: UnsignedByte

## RebootReason — Typ 2442 (0x098A)

- `value`: Int

## ResponsiveLightMode — Typ 2325 (0x0915)

- `mode`: UnsignedByte

## ReturnCode — Typ 2328 (0x0918)

- `rc`: UnsignedInt

## RhTemp — Typ 315 (0x013B)

- `temperature`: UnsignedInt
- `humidity`: UnsignedInt

## Rtc — Typ 529 (0x0211)

- `cmd`: Byte
- `rc`: Byte
- `val`: UnsignedInt

## ScaleMedappUserInfo — Typ 308 (0x0134)

- `userId`: UnsignedInt
- `height`: UnsignedShort
- `age`: UnsignedShort
- `sex`: UnsignedByte
- `fatmethod`: UnsignedByte

## ScaleSession — Typ 274 (0x0112)

- `data`: String

## ScreenList — Typ 1302 (0x0516)

- `id`: UnsignedInt
- `userid`: UnsignedInt
- `startTs`: UnsignedInt
- `endTs`: UnsignedInt
- `embeddedId`: UnsignedByte
- `source`: UnsignedByte

## ScreenState — Typ 2389 (0x0955)

- `value`: UnsignedByte

## SecureFwupdateRand — Typ 2515 (0x09D3)

- `deviceRandom`: ByteArray

## SecureFwupdateSign — Typ 2516 (0x09D4)

- `sha512`: ByteArray
- `signEd25519`: ByteArray

## Selftest — Typ 532 (0x0214)

- `dev`: UnsignedShort
- `rc`: Byte

## SendEnvMeas — Typ 2338 (0x0922)

- `userid`: UnsignedInt

## SensorId — Typ 312 (0x0138)

- `id`: String

## SetClockMode — Typ 2314 (0x090A)

- `type`: UnsignedByte

## SetTime — Typ 1296 (0x0510)

- `utc`: UnsignedInt
- `gmtOffset`: Int

## SettingsChanged — Typ 32769 (0x8001)

- `prog`: UnsignedInt

## ShortcutAction — Typ 2465 (0x09A1)

- `value`: UnsignedByte

## Shortid — Typ 2470 (0x09A6)

- `id`: UnsignedShort

## SignalAttribut — Typ 332 (0x014C)

- `value`: UnsignedInt

## SignalData — Typ 2386 (0x0952)

- `buf`: ByteArray

## SignalHeader — Typ 2380 (0x094C)

- `signaltype`: UnsignedByte
- `version`: UnsignedByte
- `userid`: UnsignedInt
- `signaltime`: Int

## SignalType — Typ 2379 (0x094B)

- `type`: UnsignedByte

## Silent — Typ 322 (0x0142)

- `value`: UnsignedByte

## SkinTemperatureMeasureResult — Typ 2496 (0x09C0)

- `tempQ7`: Short
- `integer`: Short
- `fraction`: Short

## SleepActivity — Typ 2377 (0x0949)

- `startdate`: Int
- `enddate`: Int
- `awake`: Int
- `sleepLight`: Int
- `sleepDeep`: Int
- `sleepRem`: Int
- `wakeupcount`: Int
- `durationtosleep`: Int
- `completed`: Int

## SleepActivityGet — Typ 2376 (0x0948)

- `fromUtc`: Int

## Slot — Typ 533 (0x0215)

- `cmd`: Byte
- `slot`: Short
- `reserved`: Int

## Sn19020x6MeasureResult — Typ 2495 (0x09BF)

- `valueUv`: Int
- `valueAdc`: Int

## SoftdeviceVersion — Typ 313 (0x0139)

- `version`: UnsignedInt
- `subversion`: UnsignedInt
- `companyId`: UnsignedInt

## Speed — Typ 2413 (0x096D)

- `value`: Int

## SpiFlashChunk — Typ 2373 (0x0945)

- `chunk`: UnsignedByteArray

## SpiFlashCmd — Typ 2372 (0x0944)

- `cmd`: UnsignedInt
- `arg1`: UnsignedInt
- `arg2`: UnsignedInt
- `arg3`: UnsignedInt

## Spiflash — Typ 528 (0x0210)

- `cmd`: Byte
- `rc`: Byte

## Stairs — Typ 2490 (0x09BA)

- `value`: Int

## StartTime — Typ 2418 (0x0972)

- `value`: Int

## Status — Typ 2420 (0x0974)

- `value`: Byte

## StatusChanged — Typ ?

- `prog`: UnsignedInt

## Steps — Typ 2390 (0x0956)

- `value`: Int

## StoredMeasureAction — Typ 276 (0x0114)

- `cmd`: UnsignedByte
- `rc`: Byte

## StoredMeasureData — Typ 279 (0x0117)

- `value`: Int
- `type`: UnsignedShort
- `exponent`: Short

## StoredMeasureDataExtendPos — Typ 2451 (0x0993)

- `position`: UnsignedByte

## StoredMeasureMeta — Typ 278 (0x0116)

- `uid`: UnsignedInt
- `userIdCnt`: UnsignedByte
- `userId`: UnsignedIntArray
- `attrib`: UnsignedByte
- `time`: UnsignedInt

## StoredMeasureMetaExtend — Typ 299 (0x012B)

- `algo`: UnsignedByte

## StoredMeasureStatus — Typ 277 (0x0115)

- `cnt`: Short
- `oldestMeasTime`: Int
- `wifiConfigured`: Byte

## StoredSignalData — Typ 324 (0x0144)

- `samples`: ByteArray

## StoredSignalMeta — Typ 323 (0x0143)

- `type`: UnsignedShort
- `samplingFreq`: UnsignedShort
- `format`: UnsignedByte
- `size`: UnsignedByte
- `resolution`: UnsignedByte
- `channel`: UnsignedByte

## StoredSignalMetaExtend — Typ 326 (0x0146)

- `duration`: UnsignedInt
- `totalSize`: UnsignedInt
- `filterBank`: UnsignedInt

## StripCount — Typ 2479 (0x09AF)

- `stripType`: UnsignedShort
- `count`: UnsignedShort

## SwimPoolSize — Typ 2321 (0x0911)

- `size`: UnsignedByte

## SwimStatus — Typ 2331 (0x091B)

- `state`: UnsignedByte

## SymptomListItem — Typ 2509 (0x09CD)

- `id`: UnsignedInt
- `activated`: UnsignedByte
- `timestamp`: UnsignedInt
- `label`: String

## SymptomType — Typ 2508 (0x09CC)

- `id`: UnsignedShort

## SyncRequest — Typ 320 (0x0140)

- `type`: UnsignedShort
- `reserved`: UnsignedShort

## TappingStatus — Typ 2330 (0x091A)

- `state`: UnsignedByte

## TempCalReply — Typ 2350 (0x092E)

- `pointIdx`: UnsignedByte
- `tempMili`: Int
- `rawValue`: Int

## TempCalSet — Typ 2349 (0x092D)

- `pointIdx`: UnsignedByte
- `tempMili`: Int

## TestScreen — Typ 2421 (0x0975)

- `value`: UnsignedByte

## Threshold — Typ 2469 (0x09A5)

- `id`: UnsignedShort
- `enabled`: UnsignedByte
- `exponent`: Byte
- `value`: Int

## TimeCounters — Typ 2371 (0x0943)

- `rtcCounterMsb`: UnsignedInt
- `rtcCounterLsb`: UnsignedInt
- `rtcMsMsb`: UnsignedInt
- `rtcMsLsb`: UnsignedInt
- `rtcSeconds`: UnsignedInt
- `utc`: UnsignedInt

## TimeSet — Typ 1281 (0x0501)

- `utc`: UnsignedInt
- `gmtOffset`: Int
- `dstChangeTime`: UnsignedInt
- `nextGmtOffset`: Int

## TimeSetReply — Typ 1282 (0x0502)

- `drift`: Int

## Timestamp — Typ 2410 (0x096A)

- `value`: Int

## Tmp117MeasureResult — Typ 2494 (0x09BE)

- `tempQ7`: Short
- `integer`: Short
- `fraction`: Short

## TrackerGoal — Typ 1297 (0x0511)

- `goalType`: Int
- `value`: Int

## TrackerHistory — Typ 2514 (0x09D2)

- `day0`: UnsignedInt
- `day1`: UnsignedInt
- `day2`: UnsignedInt
- `day3`: UnsignedInt
- `day4`: UnsignedInt
- `day5`: UnsignedInt
- `day6`: UnsignedInt
- `historyType`: UnsignedByte

## TrackerUser — Typ 1283 (0x0503)

- `id`: UnsignedInt
- `weight`: UnsignedInt
- `height`: UnsignedInt
- `gender`: UnsignedByte
- `birth`: Int
- `firstName`: String

## TrackerWearPos — Typ 303 (0x012F)

- `value`: UnsignedByte

## Udi — Typ 2437 (0x0985)

- `type`: Byte
- `value`: String

## Uint32 — Typ 518 (0x0206)

- `val`: UnsignedInt

## Uint64 — Typ 536 (0x0218)

- `val`: UnsignedLong

## UnitConversionParameters — Typ 327 (0x0147)

- `offset`: Int
- `gain`: Int
- `qfix`: UnsignedInt

## UnknownSteps — Typ 2370 (0x0942)

- `steps`: UnsignedInt

## UpdateFirmware — Typ 1025 (0x0401)

- `fwType`: UnsignedByte
- `fwSize`: UnsignedInt

## UserAction — Typ 2368 (0x0940)

- `action`: UnsignedByte

## UserInfo — Typ 282 (0x011A)

- `firstname`: String
- `userId`: UnsignedInt
- `pictoId`: UnsignedInt

## UserSecret — Typ 1299 (0x0513)

- `userSecret`: String

## UserUnit — Typ 281 (0x0119)

- `cmd`: UnsignedByte
- `rc`: Byte
- `type`: UnsignedShort
- `unit`: UnsignedShort

## VasistasActiRecoV1V2 — Typ 1547 (0x060B)

- `recoV1`: UnsignedShort
- `recoV2`: UnsignedShort

## VasistasActivityStatus — Typ 2348 (0x092C)

- `status`: UnsignedByte

## VasistasActivityType — Typ 2522 (0x09DA)

- `activitySubcategory`: UnsignedShort
- `level`: UnsignedShort

## VasistasAhi — Typ 2464 (0x09A0)

- `ahi`: Short
- `bdProba`: Short

## VasistasCbt — Typ 2502 (0x09C6)

- `algo`: UnsignedByte
- `attrib`: UnsignedByte
- `temperature`: Int

## VasistasDbt — Typ 2523 (0x09DB)

- `hrMaxAvg`: UnsignedByte
- `hrMinAvg`: UnsignedByte
- `inPeriodDs`: UnsignedByte
- `exPeriodDs`: UnsignedByte
- `inPeriodTargetS`: UnsignedByte
- `exPeriodTargetS`: UnsignedByte
- `durationTarget`: UnsignedByte
- `isFromEcg`: UnsignedByte
- `hrQuality`: UnsignedByte

## VasistasFlags — Typ 2461 (0x099D)

- `enabledFlags`: UnsignedShort
- `supportedFlags`: UnsignedShort

## VasistasHeartrate — Typ 2345 (0x0929)

- `heartrate`: UnsignedByte
- `quality`: UnsignedByte
- `temperature`: UnsignedShort

## VasistasHrv — Typ 2520 (0x09D8)

- `hr`: UnsignedByte
- `sdnn`: UnsignedShort
- `rmssd`: UnsignedShort
- `quality`: UnsignedByte

## VasistasRr — Typ 2521 (0x09D9)

- `rr`: UnsignedShort

## VasistasSpo2 — Typ 2453 (0x0995)

- `spo2`: UnsignedShort
- `quality`: UnsignedShort
- `error`: UnsignedShort

## VasistasSwimType — Typ 1549 (0x060D)

- `value`: UnsignedByte

## VasistasSwimV1 — Typ 1545 (0x0609)

- `mvt`: UnsignedInt
- `laps`: UnsignedByte

## VasistasType — Typ 1301 (0x0515)

- `value`: Int

## VasistasUncertainSwim — Typ 1548 (0x060C)

- `isRun`: UnsignedByte

## VasistasWristHr — Typ 2353 (0x0931)

- `heartrate`: UnsignedByte
- `quality`: UnsignedByte

## VasistasWristTemp — Typ 2354 (0x0932)

- `temperature`: UnsignedShort

## Version — Typ 2401 (0x0961)

- `value`: UnsignedByte

## VibratorPattern — Typ 2374 (0x0946)

- `id`: UnsignedByte
- `value`: UnsignedByte

## VibratorSetSimple — Typ 2511 (0x09CF)

- `durationOnMs`: UnsignedShort
- `durationOffMs`: UnsignedShort
- `nbLoop`: UnsignedByte

## WamAutoSleep — Typ 1290 (0x050A)

- `autoSleep`: Int

## WamDailyActivities — Typ 1287 (0x0507)

- `steps`: UnsignedInt
- `distance`: UnsignedInt
- `ascent`: UnsignedInt
- `descent`: UnsignedInt
- `calories`: UnsignedInt

## WamDisplayedInfo — Typ 1285 (0x0505)

- `steps`: UnsignedInt
- `distance`: UnsignedInt
- `ascent`: UnsignedInt
- `descent`: UnsignedInt
- `calories`: UnsignedInt

## WamRawData — Typ 1288 (0x0508)

- `buf`: String

## WamScreensList — Typ 1289 (0x0509)

- `screenNumbers`: UnsignedByteArray

## WamVasistasAwake — Typ 1539 (0x0603)

- `steps`: UnsignedShort
- `distance`: UnsignedInt
- `ascent`: UnsignedInt
- `descent`: UnsignedInt

## WamVasistasDuration — Typ 1538 (0x0602)

- `duration`: UnsignedShort

## WamVasistasGet — Typ 1286 (0x0506)

- `utcStart`: UnsignedInt
- `max`: UnsignedShort

## WamVasistasHead — Typ 1537 (0x0601)

- `utc`: UnsignedInt

## WamVasistasMetCal — Typ 1544 (0x0608)

- `calories`: UnsignedShort
- `met`: UnsignedShort

## WamVasistasMetCalEarned — Typ 1546 (0x060A)

- `calories`: UnsignedShort
- `met`: UnsignedShort

## WamVasistasRun — Typ 1541 (0x0605)

- `level`: UnsignedShort

## WamVasistasSleep — Typ 1543 (0x0607)

- `level`: UnsignedShort

## WamVasistasSleepDbg — Typ 1542 (0x0606)

- `level`: UnsignedShort

## WamVasistasWalk — Typ 1540 (0x0604)

- `level`: UnsignedShort

## WeightCal — Typ 524 (0x020C)

- `factoryG`: UnsignedInt
- `dac`: IntArray
- `cell50`: IntArray
- `cell100`: IntArray
- `cell150`: IntArray

## WeightVerif — Typ 530 (0x0212)

- `zWeight`: Int
- `weight`: IntArray
- `re`: Int
- `ri`: Int

## Weighttest — Typ 521 (0x0209)

- `cmd`: Byte
- `adc`: UnsignedInt
- `dac`: UnsignedInt
- `time`: UnsignedInt
- `noiseMean`: UnsignedInt
- `noisePeak`: UnsignedInt
- `deltaMax`: UnsignedInt
- `rc`: Byte

## WifiAnt — Typ 513 (0x0201)

- `flags`: UnsignedByte
- `txant`: Byte
- `rxant`: Byte

## WifiApConnect — Typ 260 (0x0104)

- `ssid`: String
- `password`: String

## WifiApScan — Typ 259 (0x0103)

- `ssid`: String
- `rssi`: Byte
- `authFlags`: UnsignedShort

## WifiConnectResult — Typ 262 (0x0106)

- `wifi`: UnsignedByte
- `dhcp`: UnsignedByte
- `dnsResolv`: UnsignedByte
- `webSrvIp`: String
- `http`: UnsignedByte
- `wsAssoc`: UnsignedByte
- `blindcode`: UnsignedInt

## WifiCountry — Typ 264 (0x0108)

- `cmd`: Byte
- `rc`: Byte
- `country`: String

## WifiEnable — Typ 270 (0x010E)

- `enable`: Byte

## WifiScanParam — Typ 258 (0x0102)

- `ssid`: String

## Wifidelay — Typ 268 (0x010C)

- `cmd`: Byte
- `rc`: Byte
- `delay`: Int

## Wl — Typ 525 (0x020D)

- `rc`: Byte
- `cmd`: UnsignedInt
- `set`: UnsignedByte
- `buf`: String

## WorkoutGpsStatus — Typ 321 (0x0141)

- `status`: UnsignedShort

## WorkoutLapState — Typ 2440 (0x0988)

- `value`: Byte
- `time`: Int
- `diff`: Int

## WorkoutMaxNumber — Typ 2493 (0x09BD)

- `value`: UnsignedByte

## WorkoutScreenGlyphData — Typ 318 (0x013E)

- `value`: ByteArray

## WorkoutScreenList — Typ 316 (0x013C)

- `screenNb`: UnsignedIntArray

## WorkoutScreenMetadata — Typ 317 (0x013D)

- `id`: UnsignedInt
- `version`: UnsignedByte
- `name`: String
- `faceMode`: UnsignedByte
- `flag`: UnsignedShort

## WorkoutScreenName — Typ 319 (0x013F)

- `value`: String

## WorkoutTotalDiff — Typ 2441 (0x0989)

- `value`: Int

## Wpakey — Typ 267 (0x010B)

- `octet`: UnsignedByteArray

## WpmBpPulse — Typ 1893 (0x0765)

- `pressure`: UnsignedInt
- `energy`: UnsignedInt
- `qwave`: UnsignedShort
- `time`: UnsignedInt
- `amp`: UnsignedShort

## WpmEvent — Typ 1894 (0x0766)

- `event`: UnsignedByte

## WpmGetPressure — Typ 1913 (0x0779)

- `pressure`: UnsignedShort

## WpmGetzero — Typ 1917 (0x077D)

- `pressureAdc`: UnsignedByte

## WpmPressure — Typ 1923 (0x0783)

- `time`: UnsignedInt
- `pression`: Short

## WpmResult — Typ 1892 (0x0764)

- `err`: UnsignedInt
- `sys`: UnsignedInt
- `dia`: UnsignedInt
- `pul`: UnsignedInt
- `pmax`: UnsignedShort
- `pmin`: UnsignedShort

## WpmSetMode — Typ 1888 (0x0760)

- `mode`: UnsignedByte

## WpmSetMotor — Typ 1912 (0x0778)

- `motorState`: UnsignedShort

## WpmSetValve — Typ 1911 (0x0777)

- `valveState`: UnsignedShort

## WpmStart — Typ 1889 (0x0761)

- `start`: UnsignedByte

## WppEvtSupport — Typ 2320 (0x0910)

- `enable`: UnsignedByte

## WppString — Typ 519 (0x0207)

- `val`: String

## WsdAlarm — Typ 2308 (0x0904)

- `hour`: UnsignedByte
- `minute`: UnsignedByte
- `day`: UnsignedByte
- `volume`: UnsignedByte
- `brightness`: UnsignedByte
- `program`: UnsignedByte
- `state`: UnsignedByte
- `span`: UnsignedByte

## WsdProgramId — Typ 2312 (0x0908)

- `type`: UnsignedByte
- `id`: UnsignedByte

## WsdProgramInfo — Typ 2313 (0x0909)

- `type`: UnsignedByte
- `id`: UnsignedByte
- `selected`: UnsignedByte
- `available`: UnsignedByte
- `progress`: UnsignedByte

## WsdProgramSettings — Typ 2310 (0x0906)

- `volume`: UnsignedByte
- `brightness`: UnsignedByte
- `type`: UnsignedByte
- `id`: UnsignedByte

## WsdScanWsmFinish — Typ 2306 (0x0902)

- `count`: UnsignedByte

## WsdScanWsmResult — Typ 2305 (0x0901)

- `vid`: UnsignedShort
- `pid`: UnsignedShort
- `name`: String
- `mac`: String
- `secret`: String
- `hardVersion`: UnsignedInt
- `mfgId`: String
- `blVersion`: UnsignedInt
- `softVersion`: UnsignedInt
- `rescueVersion`: UnsignedInt
- `userid`: UnsignedInt

## WsdSetWsmUserResult — Typ 2309 (0x0905)

- `rc`: UnsignedByte

## WsdStatus — Typ 2311 (0x0907)

- `status`: UnsignedByte

## WsdSubprogram — Typ 2333 (0x091D)

- `subprogram`: UnsignedInt

## WsdSubstatus — Typ 2319 (0x090F)

- `substatus`: UnsignedByte

## WsdWsmUser — Typ 2307 (0x0903)

- `id`: UnsignedInt
- `weight`: UnsignedInt
- `height`: UnsignedInt
- `gender`: UnsignedByte
- `birth`: Int
- `firstName`: String
- `mac`: String

## WsmLedControl — Typ 2058 (0x080A)

- `id`: UnsignedInt
- `delay`: UnsignedInt
- `timeout`: UnsignedInt
- `red`: UnsignedShort
- `green`: UnsignedShort
- `blue`: UnsignedShort
- `brightness`: UnsignedByte

## WsmMode — Typ 2048 (0x0800)

- `mode`: UnsignedByte

## WsmMotor — Typ 2050 (0x0802)

- `motorState`: UnsignedShort

## WsmPressureMvtGet — Typ 2051 (0x0803)

- `pressure`: UnsignedShort

## WsmPrivateMode — Typ 2059 (0x080B)

- `privateMode`: UnsignedByte

## WsmRawDataGet — Typ 2057 (0x0809)

- `buf`: String

## WsmUser — Typ 2055 (0x0807)

- `id`: UnsignedInt
- `weight`: UnsignedInt
- `height`: UnsignedInt
- `gender`: UnsignedByte
- `birth`: Int
- `firstName`: String

## WsmValve — Typ 2049 (0x0801)

- `valveState`: UnsignedShort

## WsmVasistasGeneral — Typ 2066 (0x0812)

- `utc`: UnsignedInt
- `presence`: UnsignedByte
- `sleepStage`: UnsignedByte
- `hrMedian`: UnsignedByte
- `hrVariability`: UnsignedByte
- `rrMedian`: UnsignedByte
- `rrAmplitudeMax`: UnsignedShort
- `rrAmplitudeMin`: UnsignedShort
- `rrFrequencyMax`: UnsignedByte
- `rrFrequencyMin`: UnsignedByte
- `value1`: UnsignedShort
- `value2`: UnsignedShort
- `value3`: UnsignedShort
- `value4`: UnsignedShort
- `value5`: UnsignedShort
- `value6`: UnsignedShort
- `value7`: UnsignedShort
- `value8`: UnsignedShort
- `value9`: UnsignedShort
- `value10`: UnsignedShort
- `value11`: UnsignedShort

## WsmVasistasGeneralV2 — Typ 2067 (0x0813)

- `utc`: UnsignedInt
- `presence`: UnsignedByte
- `sleepStage`: UnsignedByte
- `hrMedian`: UnsignedShort
- `rrMedian`: UnsignedShort
- `value1`: UnsignedInt
- `value2`: UnsignedInt
- `value3`: UnsignedInt
- `value4`: UnsignedInt
- `value5`: UnsignedInt
- `value6`: UnsignedInt
- `value7`: UnsignedInt
- `value8`: UnsignedInt
- `value9`: UnsignedInt
- `value10`: UnsignedInt
- `value11`: UnsignedShort
- `value12`: UnsignedShort
- `value13`: UnsignedShort
- `value14`: UnsignedShort
- `value15`: UnsignedShort
- `value16`: UnsignedShort

## WsmVasistasGet — Typ 2056 (0x0808)

- `utcStart`: UnsignedInt
- `max`: UnsignedShort

## WsmZeroGet — Typ 2052 (0x0804)

- `pressureAdc`: UnsignedByte

## Zmeter — Typ 526 (0x020E)

- `rc`: Byte
- `cmd`: UnsignedByte
- `re`: Int
- `ri`: Int
- `modZ`: Int

## ZmeterCal — Typ 527 (0x020F)

- `index`: UnsignedByte
- `freq`: Int
- `iCr`: IntArray
- `uCr`: IntArray
- `phCr`: IntArray

