import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class Message implements Serializable {
    private static final long serialVersionUID = 1L;
    private String type;
    private Map<String, Object> data = new HashMap<>();

    public Message(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }

    public Message put(String key, Object value) {
        data.put(key, value);
        return this;
    }

    public Object get(String key) {
        return data.get(key);
    }

    public String getString(String key) {
        Object value = data.get(key);
        return value == null ? "" : value.toString();
    }

    public int getInt(String key) {
        Object value = data.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(getString(key));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public boolean getBoolean(String key) {
        Object value = data.get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return Boolean.parseBoolean(getString(key));
    }
}