package kz.foodswap;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;

class EventsTest {
  private final ObjectMapper json =
      new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
  private final String v1 =
      """
      {"eventId":"bf907e53-178e-4ad0-b2d6-e4ffa645496a","kind":"Proposed","swapId":17,
      "version":1,"recipient":2,"sender":8}
      """;

  @Test
  void missingOptionalFieldsAreAllowed() throws Exception {
    var event = json.readValue(v1, SwapEvent.class);
    event.validate();
    assertNull(event.occurredAt());
  }

  @Test
  void futureOptionalFieldsAreIgnored() throws Exception {
    var event =
        json.readValue(
            v1.replace("}", ",\"city\":\"Almaty\",\"schemaVersion\":3}"), SwapEvent.class);
    event.validate();
    assertEquals(17L, event.swapId());
  }

  @Test
  void rejectMalformedEvent() throws Exception {
    var event = json.readValue("{}", SwapEvent.class);
    assertThrows(IllegalArgumentException.class, event::validate);
  }
}
