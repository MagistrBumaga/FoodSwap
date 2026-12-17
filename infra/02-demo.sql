BEGIN;
INSERT INTO members(name,email,password_hash,district)
SELECT n,e||'@demo.kz','$2b$10$6BzUPwAR7dBqIYhl6qAPQOxaFSCXJL2WC9VBLnGvi9tCzxoYeA7t6',d
FROM (VALUES ('Айдана','aida','Бостандыкский'),('Тимур','timur','Алмалинский'),('Дана','dana','Медеуский'),
 ('Марат','marat','Ауэзовский'),('Алия','aliya','Бостандыкский')) m(n,e,d);
INSERT INTO listings(owner_id,title,icon,amount,desired,district,expires_on)
SELECT n,t,i,a,w,district,current_date+days FROM (VALUES
(1,'Груши конференция','pear','4 шт.','Любые овощи',6),
(2,'Молодой картофель','potato','2 кг','Свежая зелень',15),
(4,'Брокколи','broccoli','2 шт.','Фрукты',3),
(5,'Рис басмати','rice','1 кг','Гречка или чечевица',130),
(1,'Морковь','carrot','800 г','Яблоки или груши',10),
(3,'Свежие огурцы','cucumber','600 г','Морковь',3),
(4,'Мандарины','orange','1 кг','Мёд',5),
(5,'Авокадо хасс','avocado','3 шт.','Сыр или помидоры',2),
(2,'Цветочный мёд','honey','500 г','Орехи',180),
(3,'Французский багет','bread','2 шт.','Фрукты',1),
(5,'Розовые помидоры','tomato','1 кг','Огурцы или зелень',4),
(2,'Алматинский апорт','apple','1,5 кг','Морковь или груши',7)
) x(n,t,i,a,w,days) JOIN members m ON m.id=x.n ORDER BY CASE i WHEN 'apple' THEN 12 WHEN 'tomato' THEN 11 WHEN 'bread' THEN 10 WHEN 'honey' THEN 9 WHEN 'avocado' THEN 8 ELSE n END;
COMMIT;
