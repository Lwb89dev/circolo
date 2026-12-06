#include <algorithm>
#include <array>
#include <jni.h>
#include "mahjong-algorithm/fan_calculator.h"
#include "mahjong-algorithm/shanten.h"

using namespace mahjong;

extern "C" JNIEXPORT jintArray JNICALL
Java_io_github_lwb89dev_circolo_mahjong_NativeMahjong_fans(
    JNIEnv *env, jobject, jintArray tiles, jintArray melds, jint win,
    jint flowers, jint flags, jint round, jint seat
) {
    const jsize count = env->GetArrayLength(tiles);
    const jsize packedCount = env->GetArrayLength(melds);
    if (count > 13 || packedCount > 12 || packedCount % 3 != 0
        || count + packedCount != 13 || win < 0 || win >= 34) return nullptr;

    std::array<jint, 13> standing{};
    std::array<jint, 12> packs{};
    env->GetIntArrayRegion(tiles, 0, count, standing.data());
    env->GetIntArrayRegion(melds, 0, packedCount, packs.data());

    calculate_param_t params{};
    params.hand_tiles.tile_count = count;
    params.hand_tiles.pack_count = packedCount / 3;
    for (int i = 0; i < count; ++i) {
        if (standing[i] < 0 || standing[i] >= 34) return nullptr;
        params.hand_tiles.standing_tiles[i] = standard_tiles<>::all[standing[i]];
    }
    for (int i = 0; i < packedCount; i += 3) {
        const auto tile = packs[i];
        if (tile < 0 || tile >= 34) return nullptr;
        params.hand_tiles.fixed_packs[i / 3] = make_pack(packs[i + 2], packs[i + 1], standard_tiles<>::all[tile]);
    }
    params.win_tile = standard_tiles<>::all[win];
    params.flower_count = flowers;
    params.win_flag = flags;
    params.prevalent_wind = static_cast<wind_t>(round);
    params.seat_wind = static_cast<wind_t>(seat);
    fan_table_t table{};
    const int total = calculate_fan(&params, &table);
    if (total < 0) return nullptr;

    // Index zero holds the total. Remaining entries hold points per pattern, including repeats.
    std::array<jint, FAN_TABLE_SIZE> result{};
    result[0] = total;
    for (int i = 1; i < FAN_TABLE_SIZE; ++i) result[i] = table[i] * fan_value<>::table[i];
    auto values = env->NewIntArray(result.size());
    if (values != nullptr) env->SetIntArrayRegion(values, 0, result.size(), result.data());
    return values;
}

// Reducing shanten is worth more than any number of effective draws among the 136 regular tiles.
static constexpr int SHANTEN_WEIGHT = 137;

static int discard_cost(JNIEnv *env, jintArray tiles, bool chinese, const jint *remaining) {
    const jsize count = env->GetArrayLength(tiles);
    const int distanceWeight = remaining == nullptr ? 1 : SHANTEN_WEIGHT;
    if (count > 13 || count % 3 != 1) return 14 * distanceWeight;
    std::array<jint, 13> raw{};
    std::array<tile_t, 13> hand{};
    env->GetIntArrayRegion(tiles, 0, count, raw.data());
    for (int i = 0; i < count; ++i) {
        if (raw[i] < 0 || raw[i] >= 34) return 14 * distanceWeight;
        hand[i] = standard_tiles<>::all[raw[i]];
    }
    int best = 14;
    useful_table_t useful{};
    auto consider = [&](auto shanten) {
        useful_table_t next{};
        const int distance = shanten(hand.data(), count, remaining == nullptr ? nullptr : &next);
        if (distance < best) std::copy_n(next, TILE_TABLE_SIZE, useful);
        else if (distance == best) {
            for (int i = 0; i < TILE_TABLE_SIZE; ++i) useful[i] = useful[i] || next[i];
        }
        best = std::min(best, distance);
    };
    consider(regular_shanten);
    if (count == 13) {
        consider(seven_pairs_shanten);
        consider(thirteen_orphans_shanten);
        if (chinese) consider(honors_and_knitted_tiles_shanten);
    }
    if (chinese && count >= 10) consider(knitted_straight_shanten);
    int cost = best * distanceWeight;
    if (remaining != nullptr) {
        for (int i = 0; i < 34; ++i) if (useful[standard_tiles<>::all[i]]) cost -= remaining[i];
    }
    return cost;
}

extern "C" JNIEXPORT jint JNICALL
Java_io_github_lwb89dev_circolo_mahjong_NativeMahjong_distance(
    JNIEnv *env, jobject, jintArray tiles, jboolean chinese
) {
    return discard_cost(env, tiles, chinese, nullptr);
}

extern "C" JNIEXPORT jint JNICALL
Java_io_github_lwb89dev_circolo_mahjong_NativeMahjong_discardCost(
    JNIEnv *env, jobject, jintArray tiles, jboolean chinese, jintArray remaining
) {
    std::array<jint, 34> stock{};
    if (env->GetArrayLength(remaining) != stock.size()) return 14 * SHANTEN_WEIGHT;
    env->GetIntArrayRegion(remaining, 0, stock.size(), stock.data());
    return discard_cost(env, tiles, chinese, stock.data());
}
