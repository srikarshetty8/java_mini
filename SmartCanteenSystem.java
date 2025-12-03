import java.util.*;
import java.io.*;
import java.net.*;
import com.sun.net.httpserver.*;

// --- Domain Classes ---

// 1. Encapsulation & Inheritance: Base User Class
abstract class User {
    private String name;
    private String id;

    public User(String name, String id) {
        this.name = name;
        this.id = id;
    }

    public String getName() { return name; }
    public String getId() { return id; }
}

// 2. Inheritance: Student Class
class Student extends User {
    public Student(String name, String id) {
        super(name, id);
    }
}

// 3. Inheritance: Staff Class
class Staff extends User {
    public Staff(String name, String id) {
        super(name, id);
    }
}

// 4. Encapsulation: MenuItem Class
class MenuItem {
    private int id;
    private String name;
    private double price;

    public MenuItem(int id, String name, double price) {
        this.id = id;
        this.name = name;
        this.price = price;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public double getPrice() { return price; }

    // Manual JSON serialization
    public String toJson() {
        return String.format("{\"id\":%d,\"name\":\"%s\",\"price\":%.2f}", id, name, price);
    }
}

// 5. Encapsulation: Order Class
class Order {
    private static int idCounter = 100;
    private int orderId;
    private Student student;
    private MenuItem item;
    private String status; // Pending, Preparing, Ready

    public Order(Student student, MenuItem item) {
        this.orderId = idCounter++;
        this.student = student;
        this.item = item;
        this.status = "Pending";
    }

    public int getOrderId() { return orderId; }
    public Student getStudent() { return student; }
    public MenuItem getItem() { return item; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    // Manual JSON serialization
    public String toJson() {
        return String.format("{\"orderId\":%d,\"studentName\":\"%s\",\"itemName\":\"%s\",\"status\":\"%s\"}", 
            orderId, student.getName(), item.getName(), status);
    }
}

// --- Main System Class (HTTP Server) ---
public class SmartCanteenSystem {
    // Data Stores
    static List<MenuItem> menu = new ArrayList<>();
    static List<Order> orders = new ArrayList<>();
    static List<User> users = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        initializeData();
        
        int port = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        
        // Define Endpoints
        server.createContext("/api/menu", new MenuHandler());
        server.createContext("/api/orders", new OrderHandler());
        server.createContext("/api/orders/update", new UpdateHandler());
        server.createContext("/api/orders/", new TrackingHandler()); // Wildcard for ID

        server.setExecutor(null); // Default executor
        System.out.println("Smart Canteen Server started on port " + port);
        System.out.println("Press Ctrl+C to stop.");
        server.start();
    }

    private static void initializeData() {
        menu.add(new MenuItem(1, "Veg Burger", 50.0));
        menu.add(new MenuItem(2, "Chicken Sandwich", 80.0));
        menu.add(new MenuItem(3, "Fried Rice", 100.0));
        menu.add(new MenuItem(4, "Coffee", 30.0));

        users.add(new Student("Alice", "S001"));
        users.add(new Staff("Chef Gordon", "ST001"));
    }

    // --- HTTP Handlers ---

    static class MenuHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            if ("GET".equals(exchange.getRequestMethod())) {
                StringBuilder json = new StringBuilder("[");
                for (int i = 0; i < menu.size(); i++) {
                    json.append(menu.get(i).toJson());
                    if (i < menu.size() - 1) json.append(",");
                }
                json.append("]");
                
                sendResponse(exchange, 200, json.toString());
            } else {
                sendResponse(exchange, 405, "Method Not Allowed");
            }
        }
    }

    static class OrderHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            String method = exchange.getRequestMethod();

            if ("GET".equals(method)) {
                // Return all orders
                StringBuilder json = new StringBuilder("[");
                for (int i = 0; i < orders.size(); i++) {
                    json.append(orders.get(i).toJson());
                    if (i < orders.size() - 1) json.append(",");
                }
                json.append("]");
                sendResponse(exchange, 200, json.toString());

            } else if ("POST".equals(method)) {
                // Create new order
                String body = readBody(exchange);
                // Simple parsing: {"studentId":"S001","itemId":"1"}
                String studentId = extractValue(body, "studentId");
                String itemIdStr = extractValue(body, "itemId");

                if (studentId == null || itemIdStr == null) {
                    sendResponse(exchange, 400, "Invalid Input");
                    return;
                }

                int itemId = Integer.parseInt(itemIdStr);
                
                // Find User and Item (Simplified logic)
                Student student = new Student("Student " + studentId, studentId); // Mock lookup
                MenuItem item = null;
                for (MenuItem m : menu) {
                    if (m.getId() == itemId) {
                        item = m;
                        break;
                    }
                }

                if (item != null) {
                    Order order = new Order(student, item);
                    orders.add(order);
                    sendResponse(exchange, 200, order.toJson());
                } else {
                    sendResponse(exchange, 404, "Item Not Found");
                }
            } else if ("OPTIONS".equals(method)) {
                sendResponse(exchange, 204, "");
            } else {
                sendResponse(exchange, 405, "Method Not Allowed");
            }
        }
    }

    static class UpdateHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            if ("POST".equals(exchange.getRequestMethod())) {
                String body = readBody(exchange);
                // {"orderId":"100","status":"Ready"}
                String orderIdStr = extractValue(body, "orderId");
                String status = extractValue(body, "status");

                if (orderIdStr == null || status == null) {
                    sendResponse(exchange, 400, "Invalid Input");
                    return;
                }

                int orderId = Integer.parseInt(orderIdStr);
                boolean found = false;
                for (Order o : orders) {
                    if (o.getOrderId() == orderId) {
                        o.setStatus(status);
                        found = true;
                        break;
                    }
                }

                if (found) {
                    sendResponse(exchange, 200, "{\"message\":\"Updated\"}");
                } else {
                    sendResponse(exchange, 404, "Order Not Found");
                }
            } else if ("OPTIONS".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 204, "");
            } else {
                sendResponse(exchange, 405, "Method Not Allowed");
            }
        }
    }

    static class TrackingHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            if ("GET".equals(exchange.getRequestMethod())) {
                // URI: /api/orders/100
                String path = exchange.getRequestURI().getPath();
                String idStr = path.substring(path.lastIndexOf('/') + 1);

                try {
                    int orderId = Integer.parseInt(idStr);
                    Order target = null;
                    for (Order o : orders) {
                        if (o.getOrderId() == orderId) {
                            target = o;
                            break;
                        }
                    }

                    if (target != null) {
                        sendResponse(exchange, 200, target.toJson());
                    } else {
                        sendResponse(exchange, 404, "{\"error\":\"Not Found\"}");
                    }
                } catch (NumberFormatException e) {
                    sendResponse(exchange, 400, "Invalid ID");
                }
            } else {
                sendResponse(exchange, 405, "Method Not Allowed");
            }
        }
    }

    // --- Helpers ---

    private static void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
    }

    private static void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
        exchange.sendResponseHeaders(statusCode, response.length());
        OutputStream os = exchange.getResponseBody();
        os.write(response.getBytes());
        os.close();
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        InputStreamReader isr = new InputStreamReader(exchange.getRequestBody(), "utf-8");
        BufferedReader br = new BufferedReader(isr);
        StringBuilder buf = new StringBuilder();
        int b;
        while ((b = br.read()) != -1) {
            buf.append((char) b);
        }
        return buf.toString();
    }

    // Very basic JSON value extractor (Assumes simple structure)
    private static String extractValue(String json, String key) {
        String search = "\"" + key + "\":";
        int start = json.indexOf(search);
        if (start == -1) return null;
        
        start += search.length();
        char firstChar = json.charAt(start);
        
        if (firstChar == '"') {
            // String value
            start++;
            int end = json.indexOf("\"", start);
            return json.substring(start, end);
        } else {
            // Number value
            int end = json.indexOf(",", start);
            if (end == -1) end = json.indexOf("}", start);
            return json.substring(start, end).trim();
        }
    }
}
