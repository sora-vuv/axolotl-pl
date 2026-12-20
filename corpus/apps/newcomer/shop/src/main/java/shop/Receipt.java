package shop;

import axl.lang.Err;
import axl.lang.Ok;
import java.util.List;

public final class Receipt {
    private Receipt() {}

    public static String print(Model.Order order) {
        StringBuilder sb = new StringBuilder("Order " + order.id() + " (" + order.status() + ")\n");
        for (Model.Item item : order.items()) {
            sb.append(item.name()).append(" x").append(item.quantity()).append(": ").append(item.lineCents()).append('\n');
        }
        sb.append("Total: ").append(Orders.total(order)).append('\n');
        sb.append("Paid by ").append(Orders.describe(order.payment()));
        return sb.toString();
    }

    public static String due(Model.Order order) {
        return switch (Orders.amountDue(order)) {
            case Ok<Long, String>(var cents) -> "due " + cents;
            case Err<Long, String>(var why) -> "cannot pay: " + why;
        };
    }

    public static Model.Order sample() {
        return new Model.Order("j1", List.of(new Model.Item("pen", Model.Category.BOOKS, 150, 2)), Model.Status.NEW, null);
    }
}
