package com.ahheng.latt2d.demo.ai;

// 通用游戏 AI 接口
// 与具体游戏无关:只要求给出"当前局面"和"思考预算",由实现自己决定怎么算
// 档位、名称、预算全部由具体的 AI 实现自行声明,框架不做任何预设
public interface GameAi<S> {

    // 获取名称
    String getName();

    // 档位标识(由实现自定,框架只用于展示与回传)
    String getLevel();

    // 该档位的默认思考预算(毫秒,0 表示不限时)
    long getBudgetMillis();

    // 思考并返回一个动作(null 表示无可用动作)
    // state:当前局面快照(实现不应修改它)
    Object chooseMove(S state);

    // 可取消的思考:对局被重置/停止时 cancel 会开始返回 true
    // 长耗时的实现应当周期性检查它并尽快返回(返回 null 表示放弃本次思考)
    // 默认实现忽略取消信号,适合瞬时完成的 AI
    default Object chooseMove(S state, AiCancel cancel) {
        return chooseMove(state);
    }

}
