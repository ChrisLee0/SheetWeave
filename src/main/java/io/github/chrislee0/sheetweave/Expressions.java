package io.github.chrislee0.sheetweave;

import java.beans.*;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.Function;
import java.util.regex.*;

/** Parse the restricted expression language once. Only values are read during iteration. */
final class Expressions {
    interface Value {
        Object get(Map<String, Object> model);
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern PATH = Pattern.compile("[a-zA-Z_]\\w*(\\.[a-zA-Z_]\\w*)*");
    private static final Pattern COMPARE = Pattern.compile("^([a-zA-Z_][\\w.]*)\\s*(==|!=|>=|<=|>|<)\\s*(.+)$");

    // Associate metadata with the actual DTO class, including its class loader. Never cache row values.
    private static final ClassValue<Map<String, Method>> GETTERS = new ClassValue<Map<String, Method>>() {
        @Override protected Map<String, Method> computeValue(Class<?> type) {
            Map<String, Method> methods = new HashMap<>();
            try {
                for (PropertyDescriptor property : Introspector.getBeanInfo(type).getPropertyDescriptors()) {
                    if (property.getReadMethod() != null) methods.put(property.getName(), property.getReadMethod());
                }
            } catch (IntrospectionException e) {
                throw new SheetWeaveException("Cannot inspect " + type.getName(), e);
            }
            return methods;
        }
    };

    static Value value(String source) {
        String text = source.trim();
        if (text.equals("null")) return model -> null;
        if (text.equals("true")) return model -> true;
        if (text.equals("false")) return model -> false;
        if (NUMBER.matcher(text).matches()) {
            BigDecimal number = new BigDecimal(text);
            return model -> number;
        }
        if (text.length() >= 2 && ((text.startsWith("'") && text.endsWith("'")) ||
                (text.startsWith("\"") && text.endsWith("\"")))) {
            String literal = text.substring(1, text.length() - 1);
            return model -> literal;
        }
        // Preserve lazy failures for unreachable branches and empty loops.
        if (!PATH.matcher(text).matches())
            return model -> { throw new SheetWeaveException("Unsupported expression: " + source); };
        String[] path = text.split("\\.");
        for (String name : path) {
            if (name.equals("class") || name.equals("classLoader"))
                return model -> { throw new SheetWeaveException("Forbidden property: " + name); };
        }
        return model -> readPath(model,path,source);
    }

    static Function<Object,Object> field(String source) {
        String[] path=source.split("\\.");
        for (String name : path)
            if (name.equals("class") || name.equals("classLoader"))
                throw new SheetWeaveException("Forbidden property: "+name);
        return record -> readPath(record,path,source);
    }

    private static Object readPath(Object current, String[] path, String source) {
        for (String name : path) current = read(current, name, source);
        return current;
    }

    private static Object read(Object target, String name, String source) {
        if (target == null) throw new SheetWeaveException("Null intermediate property in: " + source);
        if (target instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) target;
            Object result = map.get(name);
            if (result != null || map.containsKey(name)) return result;
        } else {
            Method getter = GETTERS.get(target.getClass()).get(name);
            if (getter != null) {
                try { return getter.invoke(target); }
                catch (ReflectiveOperationException ex) {
                    throw new SheetWeaveException("Cannot read: " + source, ex);
                }
            }
        }
        throw new SheetWeaveException("Unknown property: " + source);
    }

    static Predicate<Map<String, Object>> condition(String expression) {
        String text = expression.trim();
        if (text.startsWith("!")) return condition(text.substring(1)).negate();
        Matcher match = COMPARE.matcher(text);
        if (match.matches()) {
            Value left = value(match.group(1)), right = value(match.group(3));
            String op = match.group(2);
            return model -> compare(left.get(model), right.get(model), op, text);
        }
        Value flag = value(text);
        return model -> {
            Object result = flag.get(model);
            if (!(result instanceof Boolean)) throw new SheetWeaveException("Condition must be boolean: " + text);
            return (Boolean) result;
        };
    }

    private static boolean compare(Object left, Object right, String op, String text) {
        if (!(left instanceof Number && right instanceof Number)) {
            if (op.equals("==")) return Objects.equals(left, right);
            if (op.equals("!=")) return !Objects.equals(left, right);
            throw new SheetWeaveException("Ordered comparison requires two numbers: " + text);
        }
        int comparison = decimal(left).compareTo(decimal(right));
        switch (op) {
            case "==": return comparison == 0;
            case "!=": return comparison != 0;
            case ">": return comparison > 0;
            case "<": return comparison < 0;
            case ">=": return comparison >= 0;
            case "<=": return comparison <= 0;
            default: throw new AssertionError(op);
        }
    }

    private static BigDecimal decimal(Object value) {
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
    }
}
