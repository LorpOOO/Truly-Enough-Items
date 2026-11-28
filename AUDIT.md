# TEI: аудит продуктивності та пам'яті (2026-11-21)

Аудит тільки читав код, нічого не змінював. Шляхи вказані відносно `dev/lorp/tei/`, якщо не сказано інакше. Ризик у кожному пункті означає ризик змінити поведінку або вигляд.
Оцінки впливу виведено з розмірів циклів, профайлером їх не міряли.

## A. Витоки пам'яті (не очищаються при виході зі світу)

> **Статус (2026-11-22):** усі пункти A і A2 виправлено, крім застарілих записів `ModIngredientStacks` після перезавантаження ресурсів (A2.5): вони тепер очищаються при виході зі світу, але ще не при перезавантаженні.

1. **`client/gui/ItemListOverlay.java:116` `screen`** (у синглтоні). Тримає останній екран, а через нього меню, LocalPlayer, ClientLevel і RegistryAccess. Також тримає старий RecipeIndex через поля `baseFor`, `groupsFor`, `searchedIndex`, `matcherIndex` і `openRecipes`. Ніде не обнуляється.
   Виправлення: метод `reset()`, який викликати з `TeiClient.onLoggingOut`.
2. **`client/transfer/RecipeTransfer.java:33` `sigScreen`** (static). Крім того, `Cached.screen` (:197) тримає екран сильним посиланням. Метод `invalidate()` (:119) ніде не викликається.
   Виправлення: WeakReference і виклик `invalidate()` при logout.
3. **`core/IndexManager.java:42` `background`**. Завершений future тримає весь останній RecipeIndex. `clear()` його не скидає.
   Виправлення: `background = null` у `clear()`.
4. **`loot/LootNetwork.java:6-7` `cache`/`cacheKey`**. Тримають loot-таблиці та RegistryAccess інтегрованого сервера.
   Виправлення: `ServerHooks.STOPPED` → null, так само як уже зроблено в OreNetwork і StructureNetwork.
5. **`com/yanny/ali/neoforge/platform/NeoForgePlatformHelper.java:26` `PROVIDER`**. Тримає RegistryAccess останнього сервера.
   Виправлення: обнулити на server stopping.
6. **`com/yanny/ali/network/AbstractServer.java:66` `chunks`**. Стиснутий loot payload лишається після зупинки сервера.
   Виправлення: очищати в `onServerStopping`.
7. **`client/Craftables.java:25/27` `cached`/`lastIndex`**. Тримають старий індекс.
   Виправлення: скидати при logout.
8. **`dev/emi/emi/runtime/EmiTagKey.java:26` `CACHE`**. `reload()` ніде не викликається, тож теги першого світу тримаються в пам'яті, а дані застарівають.
   Виправлення: викликати `reload()` у `onTagsUpdated` та `onLoggingOut`.
9. **`com/yanny/aci/manager/CoreClientRegistry.java:34` `tooltipNodeCache`** і `GenericUtils.java:80` `teiRequestedFor`.
   Виправлення: очищати в `AliClientRegistry.loggingOut`.
10. **`com/yanny/ali/manager/AliClientRegistry.java:38/161` `loggerScheduler`**. Витік потоку: при повторному StartMessage старий executor не зупиняється.
    Виправлення: викликати `stopLogging(true)` перед новим.
11. Дрібні:
    - `compat/ldlib2/LdLib2Screens.java:37` `cachedFor` тримає екран сильним посиланням; зробити WeakReference.
    - `Favorites.ENTRIES` і `HiddenStacks.STACKS`: `reset()` не очищає списки.
    - `RecipeIndex.removalFilter` не скидається в `EmiAdapterPlugin.clear()`.
    - `JeiRuntime.registrationRemoved` очищається лише при наступній реєстрації.

### A2. Додаткові витоки (аудит 2026-11-22)

Шляхи вказано відносно `src/main/java/`.

1. **`dev/emi/emi/registry/EmiRecipes.java:17` `manager`.** Тримає всі EMI-рецепти останньої збірки: ItemStack, RecipeHolder, Component. `EmiAdapterPlugin.clear()` його не скидає.
   Виправлення: у `clear()` присвоїти порожній `Manager`.
2. **`dev/lorp/tei/client/TeiAliases.java:29-30` `ENTRIES`/`resolved`.** Аліаси джерел "jei" і "emi" захоплюють списки стеків. `clearSource` викликається тільки з `prepare()`.
   Виправлення: викликати `clearSource` у `clear()` відповідного плагіна.
3. **`dev/lorp/tei/client/History.java:10-11` `LOOKUP`/`CRAFT`.** До 216 стеків, які через компоненти тримають RegistryAccess старого сервера. `History.clear()` ніде не викликається.
   Виправлення: викликати його в `onLoggingOut`.
4. **`dev/lorp/tei/api/CategoryWorkstations.java:11` `BY_SOURCE`.** Стеки-каталізатори джерел "jei" і "emi" не скидаються при виході.
   Виправлення: `set(source, Map.of())` у `clear()` плагіна.
5. **`dev/lorp/tei/client/ModIngredientStacks.java:24-26`.** При перезавантаженні ресурсів записи для ключів, яких більше немає, лишаються до виходу. Для нагород FTB це тримає старий `Reward` → `Quest` → `ClientQuestFile`. До того ж очищення при виході відбувається тільки тому, що завантажено JeiAdapterPlugin.
   Виправлення: викликати `ModIngredientStacks.clear()` на початку кожної збірки індексу.
6. **`dev/lorp/tei/client/gui/RecipeScreenshot.java:50-85`.** Якщо під час скриншота виникає помилка (наприклад, OOM у `NativeImage`), `TextureTarget` не звільняється, і відеопам'ять витікає.
   Виправлення: перенести `destroyBuffers()` у `finally`.
7. **Дрібні:**
   - `RecipeScreen.resolve` (static) лишається, якщо закрити режим вибору через Esc;
   - `CategoryIcons` тримає іконки категорій, які вже видалено;
   - `JeiHandlers` не скидається при виході.

Нативних і GPU-витоків, крім пункту 6, не знайдено. Мульти-блоки, структури, JEI-рідини та EMI-рендер звільняють буфери правильно; фейкових світів, які б переживали вихід, немає.

Кеш `FtbLibraryCompat.cached`/`cachedIndex` (новий код) тримав старий індекс після виходу. **Вже виправлено:** тепер його скидає `clean()` при кожній заміні індексу.

## B. Рендер (щокадру)

> **Статус (2026-11-22):** виправлено B1, B2, B4, B5, B6, B9 (крім обрізання заголовка в RecipeScreen) і частково B10 (кеш JEI-handler'ів за класом екрана). Пропущено: B3 (міжкадровий ключ мав би включати кількість результатів пошуку та стан екрана для FillButton; у межах кадру сторінки вже кешуються), B7 (семантика кешу RecipeTransfer), B8 (мемоізація JEI-tooltip могла б показати застарілий текст), `TeiDraw.pageText` і заголовок RecipeScreen (кеш застарів би після зміни мови чи шрифту).

Візуальний ризик усюди нульовий, якщо не сказано інакше.

1. **`plugin/jei/JeiAdapterPlugin.java:1964-1983` `renderSlots`.** Кожен кадр створює нові TeiSlot, мапи та списки для кожного слота scroll-grid. Через це кеш `DisplayRenderer.info` щоразу промахується: щокадру знову йдуть TagTooltip, craftingRemainder і `chance()` з regex.
   Виправлення: кешувати `TeiSlot[]` per Grid за значенням `scroll`.
2. **`client/Favorites.java:92` `contains`.** Лінійний stream з порівнянням компонентів для кожної кнопки закладки щокадру.
   Виправлення: спершу порівнювати recipe id, а результат кешувати за лічильником версій.
3. **`client/gui/ItemListOverlay.java:1487-1590` `layoutOpenRecipes`/`buildFavoritePages`.** Сторінки обраного перебудовуються щокадру, бо `frameButtons` очищається кожен кадр.
   Виправлення: кешувати за ключем (версія Favorites, space, індекс, конфіг). Ризик: низький, якщо ключ неповний.
4. **`ItemListOverlay.java:1135-1176` `buildSource`/`wrap`.** Craftables і History щокадру обгортаються в нові Entry, а `Craftables.get` щокадру будує мапу по слотах.
   Виправлення: мемоізація за identity списку-джерела.
5. **`client/DefaultRecipes.java:65-88`.** Новий LinkedHashSet на кожну кнопку щокадру.
   Виправлення: кеш per TeiDisplay.
6. **`client/TeiTags.java:448-490` `renderModel`.** Щоразу створює новий ModelResourceLocation, `RandomSource.create()` і `Direction.values()`.
   Виправлення: кешувати BakedModel і зробити ці значення статичними. `g.flush()` не чіпати.
7. **`client/transfer/RecipeTransfer.java:84-94`.** Хешує весь контейнер майже щокадру, а кожні 2 с повністю чистить кеш, що дає періодичні спайки.
8. **JEI tooltip у `DisplayRenderer.java:170`.** Перебудовується щокадру. EMI вже мемоізує його на 50 мс; зробити так само для JEI. Ризик: низький.
9. Дрібні алокації:
   - `DisplayRenderer.content`: `String.valueOf(amount)` і масиви;
   - `ItemBatch.add` створює record на кожен предмет;
   - обрізання заголовка категорії в `RecipeScreen.java:593`;
   - `RecipeTreeScreen.java:295/313/354` створює нові translatable щокадру;
   - edit-mode `HiddenStacks.isHidden` на кожен слот (`ItemListOverlay.java:2174`).
10. Уже відоме: `relayout()` → `computeExclusions()` щокадру проганяє всі JEI-handler'и з `isInstance` (варто кешувати за класом екрана); `TeiDraw.pageText` до 4 разів міряє `font.width`.

## C. Індексація та пошук

> **Статус (2026-11-22):** виправлено C1–C10. C2 частково: items-only індекс тієї самої збірки передає вже пораховані tooltip'и повному індексу; імена й далі рахуються двічі. C9 частково: замість BitSet використано `ReferenceOpenHashSet`. З C11 виправлено групування через `IntArrayList` і повторне читання `default.json`. `JeiRuntime.listedItems` не змінено, бо кешований список, який віддає публічний API, могли б змінювати сторонні моди.

1. **`client/TeiGroups.java:161-169` + `ItemListOverlay.java:929-964`.** Кожен предмет перевіряється проти кожного запису групи, а `tei:variants` містить тисячі записів. Виходить приблизно 10^7–10^8 перевірок, і так двічі на reload. Те саме з `hidden.json`.
   Виправлення: `ReferenceOpenHashSet<Item>` для простих записів. Ризик: немає.
2. **`core/IndexManager.java:241/311`.** Два SearchIndex на reload: імена й tooltip'и (найдорожче) рахуються з нуля двічі.
   Виправлення: повторно використати масиви з попереднього індексу. Ризик: низький.
3. **`ItemListOverlay.java:744-776`.** Сортування списку: `hoverName`, `toString` і boxing усередині компаратора.
   Виправлення: заздалегідь порахувати ключі й сортувати `int[]` стабільним сортуванням.
4. **`core/RecipeIndex.java:190-211`.** `sortKey` склеює рядки на кожне порівняння (близько 3.4M рядків на 100k рецептів).
   Виправлення: обчислити ключі один раз.
5. **`core/RecipeIndex.java:69-83, 229-252`.** Дві мапи пошуку будуються двома проходами з boxed значеннями.
   Виправлення: один прохід з IntArrayList.
6. **`core/RecipeTree.java:97`.** `TagKey.create(c:ores)` у найглибшому циклі; edges зберігаються як boxed Long.
   Виправлення: static константа і LongOpenHashSet.
7. **`plugin/emi/EmiAdapterPlugin.java:859` + `HiddenStacks.java:204-219`.** Кожен предмет порівнюється з кожним removed EmiStack.
   Виправлення: групувати removed-стеки за key. Ризик: низький.
8. **`HiddenStacks.java:239-272`.** Config-hidden перевіряється двічі, а компоненти хешуються навіть тоді, коли мапа порожня.
9. **`core/SearchIndex.java:388-420`.** На кожен `#тег` або короткий префікс збирається HashSet майже з усіх предметів.
   Виправлення: BitSet для кожного тегу. Ризик: низький.
10. **`JeiAdapterPlugin.java:1130` та `EmiAdapterPlugin.java:455`.** Злиття info-сторінок з однаковим текстом працює за O(k²).
11. Дрібні:
    - `ItemListOverlay.java:1012` групує через `LinkedHashMap<Object, List<Integer>>`;
    - `ensureDefaultFile` читає файл з диска на main thread;
    - `JeiRuntime.listedItems/filteredItems` сканують увесь список на кожен виклик API.

## Бенчмарк

У моді вже є бенчмарк (`client/TeiBenchmark.java`): холодний і теплий rebuild індексу, пошук, lookups, кадри інвентаря та RecipeScreen. Він вмикається через `-Dtei.benchmark=true`, стартує після входу у світ і пише результат у `<gameDir>/tei-benchmark.txt`.
Знімати замір до змін і після. Ця папка є декомпільованим кодом без системи збірки, тож змінений код треба збирати з оригінального репозиторію TEI (`gradlew jar` → `roll_mod_NEO/common/jars`).
