-- ---------------------------
-- Table structure for accounts
-- ---------------------------
CREATE TABLE IF NOT EXISTS `accounts` (
  `login` VARCHAR(45) NOT NULL default '',
  `password` VARCHAR(128) ,
  `last_active` DECIMAL(20),
  `access_level` INT,
  `last_ip` VARCHAR(45), -- ipv4 & ipv6
  `last_server` int default 1,
  PRIMARY KEY (`login`)
);
