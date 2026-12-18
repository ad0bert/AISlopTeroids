package aislopteroids;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import aislopteroids.model.Asteroid;
import aislopteroids.model.Boss;
import aislopteroids.model.Bullet;
import aislopteroids.model.GameEvent;
import aislopteroids.model.World;
import engine.audio.AudioBus;
import engine.audio.AudioClip;
import engine.core.Engine;
import engine.ecs.Entity;
import engine.ecs.Scene;
import engine.render.Light;
import engine.render.Material;
import engine.render.MeshRenderer;

/**
 * Shows a {@link World} with engine entities: one per asteroid, bullet and boss, created and removed as the model's
 * objects come and go, plus explosion debris and sounds for its events.
 *
 * <p>
 * The arena wraps around, so space just goes on: everything is drawn where it is nearest to the viewer (through a wall
 * if that is shorter), and again at its copies beyond the walls, as far as the viewer can see ({@link #viewRadius}).
 * Far away everything fades out ({@code shaders/far.frag}), so things come out of the distance instead of popping up
 * where they come round the far side.
 */
final class WorldView {
  private final Engine engine;
  private final Art art;
  private final Rumble rumble;
  private final Scene scene;
  private final Map<Object, Entity> entities = new IdentityHashMap<>();
  /** The copies of each model object beyond the walls (the entity in {@link #entities} is the nearest one). */
  private final Map<Object, List<Entity>> copies = new IdentityHashMap<>();
  /** Where the copies of the object being placed are, nearest first (reused). */
  private final List<Vector3f> images = new ArrayList<>();
  private final Map<Object, Boolean> seen = new IdentityHashMap<>();
  /** The entities drawn see-through, fading out ({@link Art#far}): those far from the viewer. */
  private final Map<Entity, Boolean> faded = new IdentityHashMap<>();
  /**
   * Entities added to the scene since the last {@link #sync}: the scene adds them only at its next flush, after it
   * removes, so removing one now would leave it there for good. They are removed at the next sync instead.
   */
  private final Map<Entity, Boolean> justAdded = new IdentityHashMap<>();
  private final List<Entity> removeLater = new ArrayList<>();
  /** Child entities (the boss's dome) that go when their parent goes. */
  private final Map<Entity, List<Entity>> attached = new IdentityHashMap<>();
  private final Random random = new Random(11L);
  private final Vector3f viewer = new Vector3f();
  /** The arena's half-size, from the world last synced. */
  private float arena = new aislopteroids.model.Tuning().arena;
  private final Vector3f tmp = new Vector3f();
  private final Quaternionf turn = new Quaternionf();
  private static final Vector3f FORWARD = new Vector3f(0f, 0f, 1f);
  /**
   * Seconds over which a shot drawn at a gun closes in on where the model has it (on the line from the ship's middle,
   * through the crosshair).
   */
  static final float CONVERGE = 0.3f;
  /** Where the player's guns are now (in the world), taking turns to fire. */
  private Vector3f[] guns = { new Vector3f() };
  private int nextGun;
  /** How far each of the player's shots was from its gun when it appeared: drawn there, then less and less. */
  private final Map<Bullet, Vector3f> fromGun = new IdentityHashMap<>();
  private float bulletTime = new aislopteroids.model.Tuning().bulletTime;
  /** Seconds the world has been shown (the clock for the rumble). */
  private float time;

  WorldView(Engine engine, Art art, Rumble rumble) {
    this.engine = engine;
    this.art = art;
    this.rumble = rumble;
    this.scene = engine.scene();
  }

  /**
   * How far the viewer sees, in metres: the copies of things beyond the walls are drawn up to here, fading out from
   * {@link #fadeStart}.
   */
  static float viewRadius(float arena) {
    return fadeStart(arena) + Math.min(FADE_WIDTH, arena);
  }

  /**
   * Where things start fading out with the distance: past the arena's farthest corner, so the nearest copy of anything
   * is always solid; only the copies beyond the walls fade.
   */
  static float fadeStart(float arena) {
    return arena * (float) Math.sqrt(3) + FADE_MARGIN;
  }

  /** How far past the arena's farthest corner the fade starts, and over how much it fades out. */
  private static final float FADE_MARGIN = 2f;
  private static final float FADE_WIDTH = 40f;
  /** How much nearer than where it turned see-through something must come to turn opaque again: no flicker. */
  private static final float FADE_HYSTERESIS = 3f;

  /** Moves the entities to the model's state, as seen from {@code viewer}. Call after every world step. */
  void sync(World world, Vector3f viewerPosition, float dt) {
    this.viewer.set(viewerPosition);
    this.time += dt;
    this.arena = world.arena();
    this.engine.backend().settings().shaderGlobals.set("uFarFade",
        new Vector2f(fadeStart(this.arena), viewRadius(this.arena)));
    this.justAdded.clear(); // the scene has them now
    this.removeLater.forEach(this.scene::remove);
    this.removeLater.clear();
    this.seen.clear();
    for (Asteroid a : world.asteroids()) {
      final float reach = 2f * a.radius();
      var e = entityFor(a, a.position, reach, far -> newAsteroid(a, far));
      place(e, a.position);
      e.transform().rotation().rotateAxis(a.spinSpeed * dt, a.spinAxis);
      e = refit(a, e, reach, far -> newAsteroid(a, far));
      placeCopies(a, e, a.position, reach, far -> newAsteroid(a, far));
    }
    this.bulletTime = world.tuning().bulletTime;
    for (Bullet b : world.bullets()) {
      var e = entityFor(b, b.position, 2f, far -> newBullet(b, true, far));
      place(e, b.position);
      final var offset = this.fromGun.get(b);
      if (offset != null) {
        final float fade = 1f - (this.bulletTime - b.timeLeft) / CONVERGE;
        if (fade <= 0f) {
          this.fromGun.remove(b);
          e.transform().rotation().rotationTo(FORWARD, this.tmp.set(b.velocity).normalize());
          e.transform().scale().set(BOLT_WIDTH, BOLT_WIDTH, BOLT_LENGTH);
        } else {
          e.transform().position().fma(fade, offset);
          // thin as it leaves the gun, right under the viewer's nose, and full size where it joins its line
          final float s = 1f - 0.75f * fade;
          e.transform().scale().set(BOLT_WIDTH * s, BOLT_WIDTH * s, BOLT_LENGTH * s);
          // heading for its line as well as along it
          e.transform().rotation().rotationTo(FORWARD,
              this.tmp.set(offset).mul(-1f / CONVERGE).add(b.velocity).normalize());
        }
      }
      e = refit(b, e, 2f, far -> newBullet(b, false, far));
      placeCopies(b, e, b.position, 2f, far -> newBullet(b, false, far));
    }
    this.fromGun.keySet().retainAll(world.bullets());
    final Boss boss = world.boss();
    if (boss != null) {
      final float reach = boss.kind.radius * 1.5f;
      var e = entityFor(boss, boss.position, reach, far -> newBoss(boss.kind, true, far));
      place(e, boss.position);
      e.transform().rotation().rotateY((boss.kind == Boss.Kind.SCOUT ? 4f : 1.5f) * dt);
      e = refit(boss, e, reach, far -> newBoss(boss.kind, true, far));
      placeCopies(boss, e, boss.position, reach, far -> newBoss(boss.kind, false, far));
    }
    // what the model no longer has
    final var it = this.entities.entrySet().iterator();
    while (it.hasNext()) {
      final var entry = it.next();
      if (!this.seen.containsKey(entry.getKey())) {
        remove(entry.getValue());
        final var gone = this.copies.remove(entry.getKey());
        if (gone != null) {
          gone.forEach(this::remove);
        }
        it.remove();
      }
    }
  }

  private void remove(Entity e) {
    this.faded.remove(e);
    removeFromScene(e);
    final var children = this.attached.remove(e);
    if (children != null) {
      children.forEach(this::removeFromScene);
    }
  }

  private void removeFromScene(Entity e) {
    if (this.justAdded.containsKey(e)) {
      this.removeLater.add(e);
    } else {
      this.scene.remove(e);
    }
  }

  private void add(Entity e) {
    this.justAdded.put(e, Boolean.TRUE);
    this.scene.add(e);
  }

  /**
   * Finds where something at {@code position} is shown: its nearest copy first, then those beyond the walls that
   * reach into the view ({@code reach} is how far it reaches out from its middle). Fills {@link #images}; returns how
   * many there are.
   */
  int images(Vector3f position, float reach) {
    return images(shown(position, new Vector3f()), this.viewer, this.arena, reach, this.images);
  }

  /**
   * Where the copies of something are drawn, for a viewer at {@code viewer} in an arena of half-size {@code arena}:
   * its nearest copy {@code near} first, then every other copy that reaches ({@code reach} out from its middle) into
   * the view ({@link #viewRadius}). Fills {@code out} from its start (adding vectors as needed) and returns how many.
   */
  static int images(Vector3f near, Vector3f viewer, float arena, float reach, List<Vector3f> out) {
    final float cell = 2f * arena;
    final float limit = viewRadius(arena) + reach;
    // the nearest copy is at most an arena's half-size from the viewer along each axis
    final int k = (int) Math.floor((limit + arena) / cell);
    int n = 0;
    slot(out, n++).set(near);
    for (int i = -k; i <= k; i++) {
      for (int j = -k; j <= k; j++) {
        for (int l = -k; l <= k; l++) {
          if (i == 0 && j == 0 && l == 0) {
            continue;
          }
          final var c = slot(out, n).set(near).add(i * cell, j * cell, l * cell);
          if (c.distanceSquared(viewer) < limit * limit) {
            n++;
          }
        }
      }
    }
    return n;
  }

  private static Vector3f slot(List<Vector3f> list, int i) {
    while (list.size() <= i) {
      list.add(new Vector3f());
    }
    return list.get(i);
  }

  /**
   * Draws {@code model}'s copies beyond the walls (as far as the view reaches), each turned and sized as its nearest
   * one, {@code main}: as many entities as there are copies to show, each kept at the copy nearest to where it was.
   * {@code create} makes one, see-through and fading or not.
   */
  private void placeCopies(Object model, Entity main, Vector3f position, float reach,
      Function<Boolean, Entity> create) {
    final int n = images(position, reach) - 1;
    final var list = this.copies.computeIfAbsent(model, k -> new ArrayList<>());
    while (list.size() > n) {
      remove(list.remove(list.size() - 1));
    }
    // the copies (images 1..n) to the entities there are, each to the nearest copy still free
    final boolean[] taken = new boolean[n + 1];
    for (int c = 0; c < list.size(); c++) {
      final var e = list.get(c);
      final var p = e.transform().position();
      int best = -1;
      float bestDistance = Float.MAX_VALUE;
      for (int i = 1; i <= n; i++) {
        final float d = p.distanceSquared(this.images.get(i));
        if (!taken[i] && d < bestDistance) {
          bestDistance = d;
          best = i;
        }
      }
      taken[best] = true;
      p.set(this.images.get(best));
      e.transform().rotation().set(main.transform().rotation());
      e.transform().scale().set(main.transform().scale());
      if (bestDistance > this.arena * this.arena) {
        e.transform().snapshot(); // it came round the far side: no smear across the screen
      }
      list.set(c, refit(null, e, reach, create));
    }
    // and new entities for the rest
    for (int i = 1; i <= n; i++) {
      if (!taken[i]) {
        final var at = this.images.get(i);
        final boolean far = at.distance(this.viewer) > fadeStart(this.arena) - reach;
        final var e = create.apply(far);
        e.transform().position().set(at);
        e.transform().rotation().set(main.transform().rotation());
        e.transform().scale().set(main.transform().scale());
        e.transform().snapshot();
        add(e);
        if (far) {
          this.faded.put(e, Boolean.TRUE);
        }
        list.add(e);
      }
    }
  }

  /**
   * Swaps {@code e} for one made by {@code create} (in the same place) where it crosses into the fade (turning
   * see-through) or back out of it (opaque again); returns the entity to draw. {@code model}: the model object whose
   * nearest entity this is, or null for a copy beyond the walls.
   */
  private Entity refit(Object model, Entity e, float reach, Function<Boolean, Entity> create) {
    final boolean far = this.faded.containsKey(e);
    final float d = e.transform().position().distance(this.viewer);
    final float edge = fadeStart(this.arena) - reach;
    final boolean farNow = far ? d > edge - FADE_HYSTERESIS : d > edge;
    if (farNow == far) {
      return e;
    }
    final var next = create.apply(farNow);
    next.transform().position().set(e.transform().position());
    next.transform().rotation().set(e.transform().rotation());
    next.transform().scale().set(e.transform().scale());
    next.transform().snapshot();
    add(next);
    remove(e);
    if (farNow) {
      this.faded.put(next, Boolean.TRUE);
    }
    if (model != null) {
      this.entities.put(model, next);
    }
    return next;
  }

  /** {@code m}, or its see-through twin that fades out (see {@link Art#far}) for something made at {@code at}. */
  private Material far(Material m, Vector3f at) {
    return at.distance(this.viewer) > fadeStart(this.arena) - 10f ? this.art.far(m) : m;
  }

  /** The point where something at {@code position} is drawn: its copy nearest to the viewer. */
  Vector3f shown(Vector3f position, Vector3f dest) {
    return World.delta(this.viewer, position, dest, this.arena).add(this.viewer);
  }

  /**
   * The entity of {@code model}'s nearest copy; made (see-through and fading if it is far away) if it is new.
   * {@code reach}: how far it reaches out from its middle.
   */
  private Entity entityFor(Object model, Vector3f position, float reach, Function<Boolean, Entity> create) {
    this.seen.put(model, Boolean.TRUE);
    var e = this.entities.get(model);
    if (e == null) {
      final boolean far = shown(position, this.tmp).distance(this.viewer) > fadeStart(this.arena) - reach;
      e = create.apply(far);
      if (far) {
        this.faded.put(e, Boolean.TRUE);
      }
      this.entities.put(model, e);
      add(e);
    }
    return e;
  }

  private void place(Entity e, Vector3f position) {
    final var p = e.transform().position();
    final var target = shown(position, this.tmp);
    final boolean jumped = p.distanceSquared(target) > this.arena * this.arena;
    p.set(target);
    if (jumped) {
      e.transform().snapshot(); // it came round the far side: no smear across the screen
    }
  }

  /** A rock; {@code far}: see-through, fading out with the distance. */
  private Entity newAsteroid(Asteroid a, boolean far) {
    final var e = new Entity(a.size == Asteroid.Size.BIG ? "big rock" : "small rock");
    final var m = a.size == Asteroid.Size.BIG ? this.art.rockMaterial : this.art.smallRockMaterial;
    e.add(new MeshRenderer(this.art.rocks[Math.floorMod(a.variant, this.art.rocks.length)],
        far ? this.art.far(m) : m));
    e.transform().scale().set(a.shape).mul(a.radius());
    shown(a.position, e.transform().position());
    return e;
  }

  /** Half the width and half the length of the white-hot core of a player's laser bolt. */
  static final float BOLT_WIDTH = 0.05f;
  static final float BOLT_LENGTH = 1.6f;

  /**
   * A shot: a white-hot core stretched along its flight, in a wider, slightly longer sheath of coloured light. The
   * player's are long thin laser bolts; the enemy's are shorter, fatter blobs of plasma, slower and easier to see.
   * {@code fromGun}: a new shot of the player's, drawn from the gun whose turn it is (not a copy beyond the walls);
   * {@code far}: see-through, fading out with the distance.
   */
  private Entity newBullet(Bullet b, boolean fromGun, boolean far) {
    final var e = new Entity(b.fromBoss ? "boss shot" : "shot");
    final var core = b.fromBoss ? this.art.bossShotMaterial : this.art.shotMaterial;
    e.add(new MeshRenderer(this.art.ball, far ? this.art.far(core) : core)).castShadows = false;
    e.transform().scale().set(b.fromBoss ? 0.2f : BOLT_WIDTH, b.fromBoss ? 0.2f : BOLT_WIDTH,
        b.fromBoss ? 0.45f : BOLT_LENGTH);
    e.transform().rotation().rotationTo(FORWARD, this.tmp.set(b.velocity).normalize());
    shown(b.position, e.transform().position());
    final var glow = new Entity(e.name() + " glow");
    glow.add(new MeshRenderer(this.art.smoothBall, this.art.far(b.fromBoss ? this.art.bossShotGlow : this.art.shotGlow)))
        .castShadows = false;
    glow.transform().scale().set(b.fromBoss ? 2.4f : 3.6f, b.fromBoss ? 2.4f : 3.6f, b.fromBoss ? 1.8f : 1.12f);
    glow.transform().setParent(e.transform());
    add(glow);
    this.attached.computeIfAbsent(e, k -> new ArrayList<>()).add(glow);
    if (!b.fromBoss && fromGun) {
      // drawn from the gun whose turn it is; the model has it on the line through the crosshair
      final var gun = this.guns[this.nextGun];
      this.nextGun = (this.nextGun + 1) % this.guns.length;
      final float age = this.bulletTime - b.timeLeft;
      final var offset = new Vector3f(gun).sub(e.transform().position()).fma(age, b.velocity);
      this.fromGun.put(b, offset);
    }
    return e;
  }

  /**
   * Where the player's guns are now, in the world, in the order they take turns: shots appear at them. Call before
   * {@link #sync}.
   */
  void guns(Vector3f... at) {
    if (this.guns.length != at.length) {
      this.guns = new Vector3f[at.length];
      this.nextGun = 0;
    }
    for (int i = 0; i < at.length; i++) {
      this.guns[i] = new Vector3f(at[i]);
    }
  }

  /**
   * An enemy ship; {@code lit}: with its light (only its nearest copy lights its surroundings), {@code far}:
   * see-through, fading out with the distance.
   */
  private Entity newBoss(Boss.Kind kind, boolean lit, boolean far) {
    final boolean scout = kind == Boss.Kind.SCOUT;
    final var e = new Entity(scout ? "scout" : "boss");
    e.transform().scale().set(kind.radius); // the parts are made for radius 1
    if (lit) {
      final var glow = scout ? Light.point(1f, 0.7f, 0.15f, 3f, 20f) : Light.point(1f, 0.25f, 0.15f, 4f, 30f);
      glow.castShadows = false;
      e.add(glow);
    }
    for (var part : scout ? this.art.scoutParts : this.art.bossParts) {
      final var p = new Entity(e.name() + " part");
      p.add(new MeshRenderer(part.mesh(), far ? this.art.far(part.material()) : part.material()));
      p.transform().position().set(part.position());
      p.transform().rotation().set(part.rotation());
      p.transform().scale().set(part.scale());
      p.transform().setParent(e.transform());
      add(p);
      this.attached.computeIfAbsent(e, k -> new ArrayList<>()).add(p);
    }
    return e;
  }

  /** Sounds, debris and gamepad rumble for what happened in the last step; call after {@link #sync}. */
  void play(Iterable<GameEvent> events) {
    final var audio = this.engine.audio();
    for (GameEvent event : events) {
      switch (event) {
      case GameEvent.Shot s -> {
        audio.play2D(this.art.shot, 0.45f, AudioBus.EFFECTS);
        this.rumble.shake(0f, 0.15f, 0.06f, this.time);
      }
      case GameEvent.BossShot s -> sound(this.art.bossShot, s.position(), 1f, 1f);
      case GameEvent.AsteroidDestroyed d -> {
        final boolean big = d.size() == Asteroid.Size.BIG;
        sound(big ? this.art.bigBoom : this.art.smallBoom, d.position(), 1f, 0.9f + 0.2f * this.random.nextFloat());
        for (int i = 0, n = images(d.position(), big ? World.BIG_RADIUS : World.SMALL_RADIUS); i < n; i++) {
          rockBurst(new Vector3f(this.images.get(i)), d.velocity(), big);
        }
        shakeFrom(d.position(), big ? 0.55f : 0.3f, big ? 0.3f : 0.2f);
      }
      case GameEvent.BossHit h -> {
        sound(this.art.clang, h.position(), 1f, 1f);
        for (int i = 0, n = images(h.position(), 2f); i < n; i++) {
          final var at = new Vector3f(this.images.get(i));
          sparks(at, new Vector3f(), this.art.quality.scale(8), 0.06f, 22f);
          wreckage(at, new Vector3f(), this.art.quality.scale(3), 0.25f, 9f, this.art.bossHull, this.art.bossHull);
        }
      }
      case GameEvent.BossDestroyed d -> {
        final boolean scout = d.kind() == Boss.Kind.SCOUT;
        sound(this.art.bigBoom, d.position(), 1.2f, scout ? 1f : 0.7f);
        for (int i = 0, n = images(d.position(), d.kind().radius * 4f); i < n; i++) {
          shipBurst(new Vector3f(this.images.get(i)), d.velocity(), d.kind().radius, i == 0,
              scout ? this.art.scoutHull : this.art.bossHull, scout ? this.art.scoutFin : this.art.bossPaint,
              scout ? 5 : 7, scout ? 12 : 18, scout ? 18 : 28);
        }
        shakeFrom(d.position(), scout ? 0.7f : 0.9f, 0.5f);
      }
      case GameEvent.AsteroidsBumped b -> {
        if (b.strength() > 0.08f) {
          sound(this.art.rockBump, b.position(), 0.3f + 0.7f * b.strength(), 0.8f + 0.4f * this.random.nextFloat());
        }
        if (b.strength() > 0.3f) { // grit scraped off where they met
          sparks(shown(b.position(), new Vector3f()), new Vector3f(), this.art.quality.scale(4), 0.05f, 9f);
        }
      }
      case GameEvent.BatteryEmpty e -> audio.play2D(this.art.empty, 0.5f, AudioBus.EFFECTS);
      case GameEvent.BossAppeared a -> audio.play2D(this.art.alarm, 0.8f, AudioBus.EFFECTS);
      case GameEvent.ShipDestroyed d -> {
        audio.play2D(this.art.shipBoom, 1f, AudioBus.EFFECTS);
        shipBurst(shown(d.position(), new Vector3f()), new Vector3f(), PLAYER_SIZE, true, this.art.playerHull,
            this.art.playerPaint, 6, 16, 24);
        this.rumble.shake(1f, 0.8f, 0.7f, this.time);
      }
      case GameEvent.WaveStarted w -> audio.play2D(this.art.chime, 0.7f, AudioBus.EFFECTS);
      case GameEvent.BossLeaving l -> {
      }
      case GameEvent.BossLeft l -> {
      }
      case GameEvent.ShipRespawned r -> {
      }
      case GameEvent.ShieldDown d -> audio.play2D(this.art.shieldDown, 0.6f, AudioBus.EFFECTS);
      case GameEvent.GameOver g -> {
      }
      case GameEvent.ExtraLife l -> audio.play2D(this.art.extraLife, 0.8f, AudioBus.EFFECTS);
      case GameEvent.Hyperspace h -> {
        audio.play2D(this.art.warp, 0.9f, AudioBus.EFFECTS);
        this.rumble.shake(0.25f, 0.6f, 0.3f, this.time);
      }
      }
    }
  }

  /** Shakes the pads for an explosion at {@code position}: {@code strength} right by the viewer, less further away. */
  private void shakeFrom(Vector3f position, float strength, float seconds) {
    final float near = Rumble.nearness(shown(position, new Vector3f()).distance(this.viewer));
    if (near > 0.02f) {
      this.rumble.shake(strength * near, 0.6f * strength * near, seconds, this.time);
    }
  }

  private void sound(AudioClip clip, Vector3f position, float volume, float pitch) {
    this.engine.audio().play(clip, shown(position, new Vector3f()), volume, pitch, AudioBus.EFFECTS, 1);
  }

  /**
   * A rock breaking up: chips of rock of all sizes (many small, a few large) flung out from all through it and flying on
   * with its motion, a cloud of dust spreading and fading, and a few sparks where it was hit.
   */
  private void rockBurst(Vector3f position, Vector3f rockVelocity, boolean big) {
    final var at = shown(position, new Vector3f());
    final float radius = big ? World.BIG_RADIUS : World.SMALL_RADIUS;
    final var material = far(big ? this.art.rockMaterial : this.art.smallRockMaterial, at);
    final int chips = this.art.quality.scale(big ? 26 : 14);
    for (int i = 0; i < chips; i++) {
      final var dir = randomDirection(new Vector3f());
      final float share = 0.12f + 0.88f * (float) Math.pow(this.random.nextFloat(), 3); // mostly small
      final float size = radius * 0.3f * share;
      final float speed = (big ? 7f : 6f) * (0.6f + 0.8f * this.random.nextFloat()) / (0.35f + share);
      final var e = new Entity("rock chip");
      e.add(new MeshRenderer(this.art.chips[this.random.nextInt(this.art.chips.length)], material));
      e.transform().position().set(at).fma(radius * 0.6f * this.random.nextFloat(), dir);
      e.transform().rotation().rotationAxis((float) (2 * Math.PI * this.random.nextFloat()),
          randomDirection(new Vector3f()));
      e.transform().scale().set(size);
      e.add(new Debris(this.scene, new Vector3f(dir).mul(speed).add(rockVelocity), randomDirection(new Vector3f()),
          1f + 5f * this.random.nextFloat(), 1.6f + 1.6f * this.random.nextFloat(), size, 0.35f, 0.15f));
      add(e);
    }
    final var cloud = new Entity("dust");
    final var dustMaterial = this.art.dustMaterial(big);
    cloud.add(new MeshRenderer(this.art.dust, dustMaterial));
    cloud.transform().position().set(at);
    cloud.transform().rotation().rotationAxis((float) (2 * Math.PI * this.random.nextFloat()),
        randomDirection(new Vector3f()));
    cloud.add(new Dust(this.scene, dustMaterial, new Vector3f(rockVelocity).mul(0.9f), radius * 0.6f,
        radius * (big ? 3.2f : 2.6f), 1.4f + 0.6f * this.random.nextFloat()));
    add(cloud);
    for (int i = 0, n = this.art.quality.scale(5); i < n; i++) { // sparks: quick and bright
      final var e = new Entity("spark");
      e.add(new MeshRenderer(this.art.ball, far(this.art.fire, at)));
      e.transform().position().set(at);
      final float size = 0.08f + 0.08f * this.random.nextFloat();
      e.transform().scale().set(size);
      e.add(new Debris(this.scene, randomDirection(new Vector3f()).mul(18f + 14f * this.random.nextFloat())
          .add(rockVelocity), new Vector3f(0f, 1f, 0f), 0f, 0.2f + 0.2f * this.random.nextFloat(), size));
      add(e);
    }
  }

  /** About how big the player's ship would be, for its explosion. */
  private static final float PLAYER_SIZE = 1.4f;

  /**
   * A ship blowing up at {@code at} (where it is shown): a flash of light, overlapping fireballs that swell, cool and
   * fade, torn pieces of its hull (in its own materials) tumbling away with its motion, embers streaking out, and a
   * cloud of smoke. The counts are for the highest quality; lower qualities make fewer. Only a {@code lit} burst
   * flashes (one light for an explosion, at its nearest copy).
   */
  private void shipBurst(Vector3f at, Vector3f shipVelocity, float r, boolean lit, Material hull, Material trim,
      int puffs, int pieces, int embers) {
    final var drift = new Vector3f(shipVelocity).mul(0.3f); // the cloud keeps a little of the ship's motion
    final var quality = this.art.quality;
    if (lit && quality.explosionLight) {
      final var flash = new Entity("flash");
      flash.transform().position().set(at);
      final var light = Light.point(1f, 0.6f, 0.25f, 8f, r * 25f);
      light.castShadows = false;
      flash.add(light);
      flash.add(new Flash(this.scene, light, 0.7f));
      add(flash);
    }

    // a ragged cluster of puffs of fire, one after another, rather than one ball
    for (int i = 0, n = quality.scale(puffs); i < n; i++) {
      final var ball = new Entity("fireball");
      final var fire = this.art.fireballMaterial();
      ball.add(new MeshRenderer(this.art.smoothBall, fire)).castShadows = false;
      ball.transform().position().set(at).fma(i == 0 ? 0f : r * (0.3f + 0.4f * this.random.nextFloat()),
          randomDirection(new Vector3f()));
      ball.transform().scale().set(0f);
      final float size = r * (i == 0 ? 1.2f : 0.6f + 0.5f * this.random.nextFloat());
      ball.add(new Blast(this.scene, fire, new Vector3f(drift).fma(2f, randomDirection(new Vector3f())),
          i == 0 ? 0f : 0.03f + 0.15f * this.random.nextFloat(), size * 0.25f, size,
          0.6f + 0.5f * this.random.nextFloat()));
      add(ball);
    }

    wreckage(at, shipVelocity, quality.scale(pieces), r * 0.32f, 11f, hull, trim);
    sparks(at, drift, quality.scale(embers), 0.09f, 26f);

    final var smoke = new Entity("smoke");
    final var soot = this.art.smokeMaterial();
    smoke.add(new MeshRenderer(this.art.dust, soot));
    smoke.transform().position().set(at);
    smoke.add(new Dust(this.scene, soot, drift, r * 0.5f, r * 3.2f, 2.6f));
    add(smoke);
  }

  /** Torn pieces of hull: mostly small, a few large, flung out and tumbling, shrinking away only at the end. */
  private void wreckage(Vector3f at, Vector3f velocity, int count, float largest, float speed, Material hull,
      Material trim) {
    for (int i = 0; i < count; i++) {
      final var dir = randomDirection(new Vector3f());
      final float share = 0.2f + 0.8f * (float) Math.pow(this.random.nextFloat(), 2.5);
      final float size = largest * share;
      final var e = new Entity("wreckage");
      e.add(new MeshRenderer(this.art.shards[this.random.nextInt(this.art.shards.length)],
          far(this.random.nextFloat() < 0.75f ? hull : trim, at)));
      e.transform().position().set(at).fma(largest * this.random.nextFloat(), dir);
      e.transform().rotation().rotationAxis((float) (2 * Math.PI * this.random.nextFloat()),
          randomDirection(new Vector3f()));
      e.transform().scale().set(size);
      e.add(new Debris(this.scene, new Vector3f(dir).mul(speed * (0.5f + this.random.nextFloat()) / (0.4f + share))
          .add(velocity), randomDirection(new Vector3f()), 2f + 8f * this.random.nextFloat(),
          1.8f + 1.7f * this.random.nextFloat(), size, 0.3f, 0.1f));
      add(e);
    }
  }

  /** Glowing embers streaking out, quick to burn out. */
  private void sparks(Vector3f at, Vector3f velocity, int count, float size, float speed) {
    for (int i = 0; i < count; i++) {
      final var e = new Entity("ember");
      e.add(new MeshRenderer(this.art.ball, far(this.art.fire, at))).castShadows = false;
      e.transform().position().set(at);
      final float s = size * (0.5f + this.random.nextFloat());
      e.transform().scale().set(s);
      e.add(new Debris(this.scene, randomDirection(new Vector3f()).mul(speed * (0.5f + this.random.nextFloat()))
          .add(velocity), randomDirection(new Vector3f()), 6f, 0.4f + 0.6f * this.random.nextFloat(), s));
      add(e);
    }
  }

  private Vector3f randomDirection(Vector3f dest) {
    final float z = this.random.nextFloat() * 2f - 1f;
    final float a = (float) (2 * Math.PI * this.random.nextFloat());
    final float r = (float) Math.sqrt(1f - z * z);
    return dest.set(r * (float) Math.cos(a), r * (float) Math.sin(a), z);
  }
}
