# Как за 10 минут проверить плагин HomesPlus (перед показом клиенту)

1. Нужен Java 21. Проверка: в терминале `java -version`.
2. Собрать jar. Проще всего: после того как портфолио будет на GitHub, открой вкладку **Actions**, дождись зелёной галочки и скачай `HomesPlus` из Artifacts. Или локально: `mvn package` в папке плагина (нужен Maven), jar будет в `target/`.
3. Скачай Paper 1.21.4 с papermc.io, положи в пустую папку, запусти `java -jar paper-1.21.4.jar --nogui`, согласись с EULA (`eula=true` в eula.txt), запусти ещё раз.
4. Положи jar в `plugins/`, перезапусти сервер. В консоли должно быть `HomesPlus enabled.`
5. Зайди в игру на `localhost` и проверь:
   - `/sethome` → «Home home saved.»
   - отойди, `/home` → отсчёт 3 сек, телепорт
   - `/home` и сразу шаг в сторону → «Teleport cancelled»
   - `/sethome a`, `/sethome b`, `/sethome c` → на третьем сообщение про лимит 2
   - `/homes`, `/delhome a`
6. Если что-то не так, пришли мне текст ошибки из консоли, я поправлю.
