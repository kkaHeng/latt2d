package com.ahheng.latt2d.demo.grid.excel;

// Demo 默认工作簿
public class ExcelDefaultData {

    private final static int COL_LEVEL = 4; // 最大等级
    private final static int COL_WEIGHT = 5; // 权重

    public static ExcelWorkbook create(ExcelCellStyle defaultStyle, ExcelCellStyle headerStyle) {
        var workbook = new ExcelWorkbook();
        var defaultStyleId = workbook.addStyle(defaultStyle);
        var headerStyleId = workbook.addStyle(headerStyle);
        var sheet = workbook.addSheet("附魔表", defaultStyleId);
        for (int row = 0; row < ROWS.length; row++) {
            for (int col = 0; col < ROWS[row].length; col++) {
                var value = ROWS[row][col];
                if (value.isEmpty()) {
                    continue;
                }
                if (row == 0) {
                    sheet.setText(row, col, value).setStyleId(headerStyleId);
                } else if (col == COL_LEVEL || col == COL_WEIGHT) {
                    sheet.setNumber(row, col, Double.parseDouble(value));
                } else {
                    sheet.setText(row, col, value);
                }
            }
        }
        return workbook;
    }

    private final static String[][] ROWS = {
        // 表头
        {"附魔ID", "中文名", "英文名", "适用物品", "最大等级", "权重", "是否宝藏", "冲突附魔", "备注"},

        {"minecraft:protection", "保护", "Protection", "盔甲", "4", "10", "否", "火焰保护/爆炸保护/弹射物保护",
         "适用于头盔、胸甲、护腿、靴子\n不可用于盾牌"},

        {"minecraft:fire_protection", "火焰保护", "Fire Protection", "盔甲", "4", "5", "否", "保护/爆炸保护/弹射物保护",
         "减少火焰伤害"},

        {"minecraft:feather_falling", "摔落保护", "Feather Falling", "靴子", "4", "5", "否", "",
         "减少摔落伤害"},

        {"minecraft:blast_protection", "爆炸保护", "Blast Protection", "盔甲", "4", "2", "否", "保护/火焰保护/弹射物保护",
         "减少爆炸伤害"},

        {"minecraft:projectile_protection", "弹射物保护", "Projectile Protection", "盔甲", "4", "5", "否", "保护/火焰保护/爆炸保护",
         "减少弹射物伤害"},

        {"minecraft:respiration", "水下呼吸", "Respiration", "头盔", "3", "2", "否", "",
         "延长水下呼吸时间"},

        {"minecraft:thorns", "荆棘", "Thorns", "盔甲", "3", "1", "否", "",
         "受击时概率反伤"},

        {"minecraft:sharpness", "锋利", "Sharpness", "剑/斧", "5", "10", "否", "亡灵杀手/节肢杀手",
         "提高近战伤害"},

        {"minecraft:smite", "亡灵杀手", "Smite", "剑/斧", "5", "5", "否", "锋利/节肢杀手",
         "对亡灵额外伤害"},

        {"minecraft:bane_of_arthropods", "节肢杀手", "Bane of Arthropods", "剑/斧", "5", "5", "否", "锋利/亡灵杀手",
         "对节肢生物额外伤害"},

        {"minecraft:knockback", "击退", "Knockback", "剑", "2", "5", "否", "",
         "增加击退距离"},

        {"minecraft:looting", "抢夺", "Looting", "剑", "3", "2", "否", "",
         "增加生物掉落"},

        {"minecraft:efficiency", "效率", "Efficiency", "工具", "5", "10", "否", "",
         "提高挖掘速度"},

        {"minecraft:silk_touch", "精准采集", "Silk Touch", "工具", "1", "1", "否", "时运",
         "掉落原方块"},

        {"minecraft:fortune", "时运", "Fortune", "工具", "3", "2", "否", "精准采集",
         "增加方块掉落"},

        {"minecraft:unbreaking", "耐久", "Unbreaking", "可损坏物品", "3", "5", "否", "",
         "概率不消耗耐久"},

        {"minecraft:mending", "经验修补", "Mending", "可损坏物品", "1", "2", "是", "无限",
         "用经验修复耐久；与“无限”冲突。这是一段用于测试自动换行和列宽自适应的较长备注（符号 < > & 仅作渲染测试）"},

        {"minecraft:infinity", "无限", "Infinity", "弓", "1", "1", "否", "经验修补",
         "弓不消耗箭矢；与“经验修补”冲突"},

        {"minecraft:loyalty", "忠诚", "Loyalty", "三叉戟", "3", "5", "否", "激流",
         "投掷后返回"},

        {"minecraft:riptide", "激流", "Riptide", "三叉戟", "3", "2", "否", "忠诚/引雷",
         "水中或雨中发射自身"},

        {"minecraft:multishot", "多重射击", "Multishot", "弩", "1", "2", "否", "穿透",
         "一次发射三支箭"},

        {"minecraft:piercing", "穿透", "Piercing", "弩", "4", "10", "否", "多重射击",
         "箭矢可穿透多个目标"},

        {"minecraft:soul_speed", "灵魂疾行", "Soul Speed", "靴子", "3", "1", "是", "",
         "在灵魂沙/灵魂土上加速"},

        {"minecraft:swift_sneak", "迅捷潜行", "Swift Sneak", "护腿", "3", "1", "是", "",
         "提高潜行速度"},

        {"minecraft:frost_walker", "冰霜行者", "Frost Walker", "靴子", "2", "2", "是", "深海探索者",
         "水面结冰；与“深海探索者”冲突"},

        {"minecraft:depth_strider", "深海探索者", "Depth Strider", "靴子", "3", "2", "否", "冰霜行者",
         "提高水中移动速度"},

        {"minecraft:binding_curse", "绑定诅咒", "Binding Curse", "盔甲", "1", "1", "是", "",
         "无法卸下"},

        {"minecraft:vanishing_curse", "消失诅咒", "Vanishing Curse", "可损坏物品", "1", "1", "是", "",
         "死亡后物品消失"}
    };

}
