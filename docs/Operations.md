# Демонстрация отказов

Используйте локальную учебную базу. Открывайте команды из корневой папки проекта. До экспериментов убедитесь, что интеграционный тест прошёл. Закончите каждый опыт и восстановите компонент перед следующим. Сначала убедитесь, что все три узла работают.

## 1. Асинхронная доставка

~~~sh
docker compose stop worker
~~~

Создайте предложение через браузер. Запись немедленно видна в «Обменах». В статистике количество созданных событий увеличивается. Когда relay получит подтверждение от Kafka, очередь отправки станет пустой, хотя обработчик остановлен. Уведомление ещё не появится.

~~~sh
docker compose start worker
docker compose logs --tail 30 worker
~~~

После назначения партиций обработчик продолжит чтение с сохранённых смещений. Сопоставьте счётчики «Событий создано» и «Обработано». Если API работает и Kafka недоступна, неопубликованные события остаются в outbox. Перезапуск worker решает только проблему чтения из Kafka.

## 2. Порядок сообщений, повтор и DLT

~~~sh
docker compose exec primary psql -U postgres -d foodswap -c "SELECT seq,swap_id,version,payload->>'kind' AS event,sent_at FROM outbox ORDER BY seq DESC LIMIT 10"
docker compose exec kafka1 /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka1:9092 --describe --topic foodswap.events
docker compose exec kafka1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka1:9092 --topic foodswap.events --from-beginning --max-messages 1 --property print.key=true
~~~

После хотя бы одного обработанного события можно имитировать потерю подтверждения relay. Сначала посмотрите количество уведомлений, затем выполните команды ниже. Подождите несколько секунд и проверьте журнал. Уведомления не дублируются, поскольку повторная вставка event_id в inbox не проходит.

~~~sh
docker compose exec primary psql -U postgres -d foodswap -c "UPDATE outbox SET sent_at=NULL WHERE seq=(SELECT min(seq) FROM outbox)"
docker compose exec primary psql -U postgres -d foodswap -c "SELECT count(*) FROM notifications"
~~~

В отдельном эксперименте отправьте некорректное сообщение. Команда подходит для PowerShell и Bash.

~~~sh
echo invalid-json | docker compose exec -T kafka1 /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka1:9092 --topic foodswap.events
docker compose exec kafka1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server kafka1:9092 --topic foodswap.events.DLT
~~~

Выполните вторую команду спустя несколько секунд. Ожидается рост смещения одной партиции DLT. Обработчик делает две повторные попытки с паузой в секунду для повторяемых ошибок. Для исправления сообщения потребуются ручной разбор причины и контролируемая повторная отправка.

## 3. Задержка чтения с реплики

Убедитесь, что статистика показывает чтение с реплики. Приостановите воспроизведение WAL на короткое время.

~~~sh
docker compose exec replica psql -U postgres -d foodswap -c "SELECT pg_wal_replay_pause()"
~~~

Создайте новое предложение. Счётчик обработанных событий на primary вырастет после потребления. Счётчик истории на реплике временно отстанет. Обязательно возобновите применение журнала.

~~~sh
docker compose exec replica psql -U postgres -d foodswap -c "SELECT pg_wal_replay_resume()"
docker compose exec replica psql -U postgres -d foodswap -c "SELECT pg_is_in_recovery(),count(*) FROM event_history"
~~~

Если replica остановлена, API продолжает работать с primary, статистика сообщает о недоступности отчёта. При длительной паузе растёт расход диска. Держать воспроизведение остановленным после демонстрации не нужно.

## 4. Выбор нового контроллера Kafka

~~~sh
docker compose exec kafka1 /opt/kafka/bin/kafka-metadata-quorum.sh --bootstrap-server kafka1:9092 describe --status
~~~

Найдите LeaderId. Пример ниже рассчитан на LeaderId 2. Если активный контроллер другой, замените kafka2 на соответствующий сервис, а запрос статуса выполните на оставшемся работающем узле.

~~~sh
docker compose stop kafka2
docker compose exec kafka1 /opt/kafka/bin/kafka-metadata-quorum.sh --bootstrap-server kafka1:9092 describe --status
docker compose start kafka2
~~~

Сравните LeaderId и LeaderEpoch после выборов. Два из трёх контроллеров образуют большинство. Возможна временная задержка обработки. Проверьте полное восстановление списка Isr в описании топика. При потере большинства кворум метаданных недоступен.

## 5. Масштабирование потребителей

~~~sh
docker compose up -d --no-deps --scale worker=2 worker
docker compose exec kafka1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka1:9092 --describe --group foodswap-notifications-v1
docker compose up -d --no-deps --scale worker=1 worker
~~~

Каждый процесс создаёт два потребителя. При шести партициях в одной группе одновременно читать могут до шести потребителей. Горячий ключ одного обмена остаётся в одной партиции.
