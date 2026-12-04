package org.sky.service.repository;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.sky.service.exception.DataAccessException;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.EmailAddress;
import org.sky.service.model.Option;
import org.sky.service.model.PromoCode;
import org.sky.service.model.Subscription;
import org.sky.service.model.UserSubscription;

/** Хранит брони клуба, их VR-опции и промокоды в базе H2. */
public final class SubscriptionRepository {
  private final String jdbcUrl;

  public SubscriptionRepository(String jdbcUrl) {
    this.jdbcUrl = Objects.requireNonNull(jdbcUrl);
  }

  public void initDatabase() {
    try (InputStream resource = SubscriptionRepository.class.getResourceAsStream("/schema.sql")) {
      if (resource == null) {
        throw new IOException("В ресурсах приложения отсутствует schema.sql.");
      }
      String schema = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
      try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
        for (String ddl : schema.split(";")) {
          if (!ddl.isBlank()) {
            try (PreparedStatement statement = connection.prepareStatement(ddl)) {
              statement.execute();
            }
          }
        }
      }
    } catch (IOException | SQLException e) {
      throw new DataAccessException("Не удалось создать таблицы базы данных.", e);
    }
  }

  public void save(String email, Subscription sub)
      throws DuplicateSubscriptionException, PromoCodeExpiredException {
    String key = EmailAddress.normalize(email);
    Objects.requireNonNull(sub, "Укажите регистрируемую бронь.");
    if (!key.equals(sub.getEmail()) || sub.getPhone() == null) {
      throw new InvalidSubscriptionException("Укажите email и телефон клиента для этой брони.");
    }
    sub.calculateBillingPrice();
    try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
      connection.setAutoCommit(false);
      try {
        insertSubscription(connection, key, sub);
        insertOptions(connection, key, sub.getOptions());
        insertAdditionalPromos(connection, key, sub.getPromos());
        connection.commit();
      } catch (SQLException | DuplicateSubscriptionException | RuntimeException e) {
        rollBack(connection, e);
        throw e;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Не удалось сохранить бронь для " + key + ".", e);
    }
  }

  private void insertSubscription(Connection connection, String email, Subscription sub)
      throws SQLException, DuplicateSubscriptionException {
    String sql = """
        INSERT INTO subscriptions (email, phone, owner_name, sub_type, plan_name, base_price,
            balance, licenses_count, promo_code, promo_discount, promo_expiration)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
    try (PreparedStatement insert = connection.prepareStatement(sql)) {
      insert.setString(1, email);
      insert.setString(2, sub.getPhone());
      insert.setString(3, sub.getOwnerName());
      insert.setString(4, sub instanceof CorporateSubscription ? "CORPORATE" : "USER");
      insert.setString(5, sub.getZone());
      insert.setBigDecimal(6, sub.getBasePrice());
      insert.setBigDecimal(7, sub.getBalance());
      insert.setInt(8, sub.getSeatCount());
      List<PromoCode> promos = sub.getPromos();
      if (promos.isEmpty()) {
        insert.setNull(9, Types.VARCHAR);
        insert.setNull(10, Types.INTEGER);
        insert.setNull(11, Types.DATE);
      } else {
        bindPromo(insert, 9, promos.get(0));
      }
      insert.executeUpdate();
    } catch (SQLException e) {
      // У основной таблицы только один уникальный ключ — email.
      if ("23505".equals(e.getSQLState())) {
        throw new DuplicateSubscriptionException("Бронь на адрес " + email + " уже зарегистрирована.", e);
      }
      throw e;
    }
  }

  private void insertOptions(Connection connection, String email, List<Option> options) throws SQLException {
    String sql = """
        INSERT INTO subscription_options (subscription_email, option_name, option_price, rental_minutes)
        VALUES (?, ?, ?, ?)
        """;
    try (PreparedStatement insert = connection.prepareStatement(sql)) {
      for (Option option : options) {
        insert.setString(1, email);
        insert.setString(2, option.getName());
        insert.setBigDecimal(3, option.getPricePerMinute());
        insert.setInt(4, option.getMinutes());
        insert.addBatch();
      }
      insert.executeBatch();
    }
  }

  private void insertAdditionalPromos(Connection connection, String email, List<PromoCode> promos)
      throws SQLException {
    String sql = """
        INSERT INTO additional_promos (subscription_email, promo_order, promo_code, promo_discount, promo_expiration)
        VALUES (?, ?, ?, ?, ?)
        """;
    try (PreparedStatement insert = connection.prepareStatement(sql)) {
      for (int i = 1; i < promos.size(); i++) {
        insert.setString(1, email);
        insert.setInt(2, i);
        bindPromo(insert, 3, promos.get(i));
        insert.addBatch();
      }
      insert.executeBatch();
    }
  }

  private void bindPromo(PreparedStatement insert, int start, PromoCode promo) throws SQLException {
    insert.setString(start, promo.getCode());
    insert.setInt(start + 1, promo.getDiscountPercent());
    insert.setObject(start + 2, promo.getExpirationDate());
  }

  public Optional<Subscription> findByEmail(String email) {
    return loadSubscriptions(EmailAddress.normalize(email)).stream().findFirst();
  }

  public List<Subscription> findAll() {
    return loadSubscriptions(null);
  }

  private List<Subscription> loadSubscriptions(String email) {
    try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
      // Все три выборки видят один снимок базы, даже если параллельно регистрируют клиента.
      connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
      connection.setAutoCommit(false);
      try {
        Map<String, Subscription> subscriptions = readParents(connection, email);
        readOptions(connection, email, subscriptions);
        readAdditionalPromos(connection, email, subscriptions);
        connection.commit();
        return List.copyOf(subscriptions.values());
      } catch (SQLException | RuntimeException e) {
        rollBack(connection, e);
        throw e;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Не удалось прочитать брони из базы данных.", e);
    }
  }

  private Map<String, Subscription> readParents(Connection connection, String email) throws SQLException {
    String sql = """
        SELECT * FROM subscriptions WHERE email = COALESCE(?, email) ORDER BY email
        """;
    Map<String, Subscription> result = new LinkedHashMap<>();
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setString(1, email);
      try (ResultSet row = query.executeQuery()) {
        while (row.next()) {
          String owner = row.getString("owner_name");
          BigDecimal price = row.getBigDecimal("base_price");
          String zone = row.getString("plan_name");
          BigDecimal balance = row.getBigDecimal("balance");
          Subscription sub = switch (row.getString("sub_type")) {
            case "USER" -> new UserSubscription(owner, price, zone, balance);
            case "CORPORATE" -> new CorporateSubscription(owner, price, zone, row.getInt("licenses_count"), balance);
            default -> throw new SQLException("Неизвестный тип брони.");
          };
          sub.setContacts(row.getString("email"), row.getString("phone"));
          if (row.getString("promo_code") != null) {
            sub.addPromo(readPromo(row));
          }
          result.put(sub.getEmail(), sub);
        }
      }
    }
    return result;
  }

  private void readOptions(Connection connection, String email, Map<String, Subscription> subscriptions)
      throws SQLException {
    String sql = """
        SELECT * FROM subscription_options
        WHERE subscription_email = COALESCE(?, subscription_email) ORDER BY subscription_email, id
        """;
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setString(1, email);
      try (ResultSet row = query.executeQuery()) {
        while (row.next()) {
          Subscription sub = subscriptions.get(row.getString("subscription_email"));
          sub.addOption(new Option(row.getString("option_name"), row.getBigDecimal("option_price"),
              row.getInt("rental_minutes")));
        }
      }
    }
  }

  private void readAdditionalPromos(Connection connection, String email, Map<String, Subscription> subscriptions)
      throws SQLException {
    String sql = """
        SELECT * FROM additional_promos
        WHERE subscription_email = COALESCE(?, subscription_email) ORDER BY subscription_email, promo_order
        """;
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setString(1, email);
      try (ResultSet row = query.executeQuery()) {
        while (row.next()) {
          subscriptions.get(row.getString("subscription_email")).addPromo(readPromo(row));
        }
      }
    }
  }

  private PromoCode readPromo(ResultSet row) throws SQLException {
    return new PromoCode(row.getString("promo_code"), row.getInt("promo_discount"),
        row.getObject("promo_expiration", LocalDate.class));
  }

  public BigDecimal debit(String email, BigDecimal price)
      throws InsufficientFundsException, SubscriptionNotFoundException {
    String key = EmailAddress.normalize(email);
    if (price == null || price.signum() < 0) {
      throw new IllegalArgumentException("Сумма списания должна быть неотрицательной.");
    }
    BigDecimal payment = price.setScale(2, RoundingMode.UNNECESSARY);
    try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
      connection.setAutoCommit(false);
      try (PreparedStatement select = connection.prepareStatement(
               "SELECT balance FROM subscriptions WHERE email = ? FOR UPDATE");
           PreparedStatement update = connection.prepareStatement(
               "UPDATE subscriptions SET balance = ? WHERE email = ?")) {
        select.setString(1, key);
        BigDecimal balance;
        try (ResultSet row = select.executeQuery()) {
          if (!row.next()) {
            throw new SubscriptionNotFoundException("Бронь для " + key + " в CyberArena не найдена.");
          }
          balance = row.getBigDecimal("balance");
        }
        if (balance.compareTo(payment) < 0) {
          throw new InsufficientFundsException(
              "Для оплаты нужно " + payment + " руб., доступно " + balance + " руб.");
        }
        BigDecimal remainder = balance.subtract(payment);
        update.setBigDecimal(1, remainder);
        update.setString(2, key);
        update.executeUpdate();
        connection.commit();
        return remainder;
      } catch (SQLException | InsufficientFundsException | SubscriptionNotFoundException | RuntimeException e) {
        rollBack(connection, e);
        throw e;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Не удалось списать оплату для " + key + ".", e);
    }
  }

  private void rollBack(Connection connection, Exception failure) {
    try {
      connection.rollback();
    } catch (SQLException rollbackFailure) {
      failure.addSuppressed(rollbackFailure);
    }
  }
}
