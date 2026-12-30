package com.ghostar.autototem;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

/**
 * Ghostar Auto Totem：没有快捷键，装上就生效。
 *
 * <p>每个客户端 tick 检查一次副手（左手）：只要副手不是不死图腾、而背包
 * （含快捷栏）里有不死图腾，就自动把图腾换到副手，原来副手上的物品
 * 换回图腾原来所在的格子，不会丢失。背包里没有图腾时什么都不做，
 * 副手可以照常放盾牌、食物等其他物品。
 *
 * <p>这样每次图腾触发保命后，只要背包里还有图腾，下一颗会自动补到
 * 副手，不用再手动开背包换。
 *
 * <p>换位用的是原版 F 键同款的 SWAP 操作（按钮 40 = 副手格），一次操作
 * 完成、服务器端认，和手动按 F 换位没有区别。
 */
public class GhostarAutoTotemClient implements ClientModInitializer {

    /**
     * 两次换位尝试之间的最小间隔（tick）。换位在客户端是即时预测的，
     * 正常情况下一拍就补好、不会重复尝试；这个间隔只是防止服务器
     * 拒绝/回滚时每 tick 发一个包刷屏。图腾刚触发后的第一次补位
     * 不受影响，仍然是立刻补。
     */
    private static final int RETRY_COOLDOWN_TICKS = 10;

    private int cooldownTicks = 0;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }
        if (client.player == null || client.gameMode == null || client.level == null) {
            return;
        }
        // 死了或旁观模式不换；重生后会自动补上
        if (!client.player.isAlive() || client.player.isSpectator()) {
            return;
        }
        // 副手已经是图腾，什么都不用做
        if (client.player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING) {
            return;
        }
        // 开着箱子/商店等外部容器时先不动（格子编号对不上玩家背包，
        // 也避免打扰正在整理箱子的操作），关掉后下一 tick 自动补。
        // 只开自己的背包界面时照常补。
        if (client.player.containerMenu != client.player.inventoryMenu) {
            return;
        }
        // 鼠标上正拿着物品（拖拽中）时先不换，免得和手动操作打架
        if (!client.player.containerMenu.getCarried().isEmpty()) {
            return;
        }

        int totemSlot = findTotemSlot(client);
        if (totemSlot < 0) {
            // 背包里没有图腾：副手爱放什么放什么，不干预
            return;
        }

        // 背包下标换算成背包菜单的格子编号：
        // 快捷栏 0–8 对应菜单 36–44，背包区 9–35 与菜单编号相同。
        int menuSlot = totemSlot < 9 ? 36 + totemSlot : totemSlot;
        client.gameMode.handleContainerInput(
                client.player.inventoryMenu.containerId,
                menuSlot,
                Inventory.SLOT_OFFHAND,
                ContainerInput.SWAP,
                client.player);
        cooldownTicks = RETRY_COOLDOWN_TICKS;
    }

    /**
     * 找背包里的一颗不死图腾，返回背包下标（0–35），没有返回 -1。
     * 先找背包区（9–35）、再找快捷栏（0–8），这样快捷栏里的图腾
     * 会留到最后才动，不打乱快捷栏布局。
     */
    private int findTotemSlot(Minecraft client) {
        Inventory inventory = client.player.getInventory();
        for (int i = 9; i < 36; i++) {
            if (inventory.getItem(i).getItem() == Items.TOTEM_OF_UNDYING) {
                return i;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (inventory.getItem(i).getItem() == Items.TOTEM_OF_UNDYING) {
                return i;
            }
        }
        return -1;
    }
}
