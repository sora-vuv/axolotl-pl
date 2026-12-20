"""Independent shortest-path checks for the retained Axolotl routes application."""
import random


def verify_routes(run, data):
    def oracle(n, edges, source):
        distances = [None]*n
        distances[source] = 0
        for _ in range(n-1):
            changed = False
            for a,b,w in edges:
                if distances[a] is not None:
                    candidate = distances[a]+w
                    if distances[b] is None or candidate < distances[b]:
                        distances[b] = candidate
                        changed = True
            if not changed: break
        return ''.join(f'{i},{distance if distance is not None else "unreachable"}\n' for i,distance in enumerate(distances))

    rng = random.Random(68)
    graphs = [(8,[(i,i+1,1000000000) for i in range(7)]),
              (5,[(0,1,100),(0,2,1),(2,1,1),(1,3,0),(3,3,0),(0,2,2)])]
    for _ in range(50):
        n = rng.randrange(1,66)
        edges = [(rng.randrange(n),rng.randrange(n),rng.choice([0,1,2,1000000000,rng.randrange(10000)]))
                 for _ in range(rng.randrange(n*7+1))]
        graphs.append((n,edges))
    path_checks = 0
    source_checks = 0
    for index,(n,edges) in enumerate(graphs):
        path = data/f'graph-{index}.csv'
        path.write_text(str(n)+'\n'+''.join(f'{a},{b},{w}\n' for a,b,w in edges))
        for source in sorted({0,rng.randrange(n)}):
            actual = run(path,source)
            expected = oracle(n,edges,source)
            assert actual == expected, (index,source,actual,expected)
            path_checks += n
            source_checks += 1

    invalid = [('', 'missing node count'), ('x\n', 'invalid node count'), ('0\n','node count out of range'),
               ('1001\n','node count out of range'), ('2\n0,1\n','invalid edge at line 2'),
               ('2\n0,1,x\n','invalid edge at line 2'), ('2\n0,1,-1\n','edge out of range at line 2'),
               ('2\n0,1,1000000001\n','edge out of range at line 2'), ('2\n0,2,1\n','edge out of range at line 2'),
               ('2\n-1,1,1\n','edge out of range at line 2')]
    for index,(text,message) in enumerate(invalid):
        path = data/f'invalid-{index}.csv'
        path.write_text(text)
        assert run(path,0) == f'error: {message}\n'
    assert run(data/'missing.csv',0) == 'error: cannot read graph\n'
    valid = data/'graph-0.csv'
    assert run(valid,'x') == 'error: invalid source\n'
    assert run(valid,8) == 'error: source out of range\n'
    assert run() == 'usage: Routes <graph.csv> <source>\n'
    metadata = {'seed':68,'graphs':len(graphs),'source_checks':source_checks,'node_distances':path_checks,
                'error_and_usage_cases':len(invalid)+4,'oracle':'Bellman-Ford with unbounded Python integers'}
    return metadata
